package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.Position;
import com.warehouse.simulator.model.PositionState;
import com.warehouse.simulator.model.ZoneType;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * add_locations_batch 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class AddLocationsBatchTool implements AiTool {
    private final PositionService positionService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(AddLocationsBatchTool.class);

    public AddLocationsBatchTool(PositionService positionService, ToolRegistry toolRegistry) {
        this.positionService = positionService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("add_locations_batch", this::execute);
        log.info("[AddLocationsBatchTool] 已注册");
    }

    @Override
    public String getName() {
        return "add_locations_batch";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("add_locations_batch");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("add_locations_batch");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    JSONArray locations = args.get("locations") instanceof JSONArray
                            ? (JSONArray) args.get("locations")
                            : null;

                    if (locations == null || locations.isEmpty()) {
                        return "{\"error\": \"locations 数组不能为空\"}";
                    }

                    JSONObject resp = new JSONObject();
                    JSONArray successList = new JSONArray();
                    JSONArray failList = new JSONArray();

                    for (int i = 0; i < locations.size(); i++) {
                        JSONObject loc = locations.getJSONObject(i);
                        String locationCode = loc.getStr("locationCode");
                        if (locationCode == null || locationCode.trim().isEmpty()) {
                            JSONObject fail = new JSONObject();
                            fail.set("index", i);
                            fail.set("reason", "locationCode 为空");
                            failList.add(fail);
                            continue;
                        }
                        locationCode = locationCode.trim();

                        try {
                            if (positionService.getPosition(locationCode) != null) {
                                JSONObject fail = new JSONObject();
                                fail.set("locationCode", locationCode);
                                fail.set("reason", "库位已存在");
                                failList.add(fail);
                                continue;
                            }

                            String zoneTypeStr = loc.getStr("zoneType", "INBOUND_BUFFER");
                            ZoneType zoneType;
                            try {
                                zoneType = ZoneType.fromCode(zoneTypeStr);
                            } catch (IllegalArgumentException e) {
                                JSONObject fail = new JSONObject();
                                fail.set("locationCode", locationCode);
                                fail.set("reason", "无效区域类型: " + zoneTypeStr);
                                failList.add(fail);
                                continue;
                            }

                            String stateStr = loc.getStr("state", "FREE");
                            PositionState state;
                            try {
                                state = PositionState.valueOf(stateStr);
                            } catch (IllegalArgumentException e) {
                                JSONObject fail = new JSONObject();
                                fail.set("locationCode", locationCode);
                                fail.set("reason", "无效状态: " + stateStr);
                                failList.add(fail);
                                continue;
                            }

                            if (!zoneType.isValidState(state)) {
                                JSONObject fail = new JSONObject();
                                fail.set("locationCode", locationCode);
                                fail.set("reason", "区域 " + zoneType.getDesc() + " 不允许状态 " + state.getDesc());
                                failList.add(fail);
                                continue;
                            }

                            String aisleCode = loc.getStr("aisleCode", "-");
                            Integer rowNo = loc.getInt("rowNo");
                            Integer columnNo = loc.getInt("columnNo");
                            Integer layerNo = loc.getInt("layerNo");

                            Position pos = new Position(locationCode, zoneType, state, aisleCode, rowNo, columnNo, layerNo);
                            positionService.addPosition(pos);
                            JSONObject s = new JSONObject();
                            s.set("locationCode", locationCode);
                            s.set("zoneType", zoneType.getDesc());
                            s.set("state", state.getDesc());
                            successList.add(s);
                        } catch (Exception e) {
                            JSONObject fail = new JSONObject();
                            fail.set("locationCode", locationCode);
                            fail.set("reason", e.getMessage());
                            failList.add(fail);
                        }
                    }

                    resp.set("success", failList.isEmpty());
                    resp.set("total", locations.size());
                    resp.set("successCount", successList.size());
                    resp.set("failCount", failList.size());
                    resp.set("successList", successList);
                    resp.set("failList", failList);
                    return resp.toString();
                }
        } catch (Exception e) {
            log.error("[add_locations_batch] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
