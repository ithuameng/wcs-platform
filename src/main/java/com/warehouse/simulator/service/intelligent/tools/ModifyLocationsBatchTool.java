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
 * modify_locations_batch 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class ModifyLocationsBatchTool implements AiTool {
    private final PositionService positionService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ModifyLocationsBatchTool.class);

    public ModifyLocationsBatchTool(PositionService positionService, ToolRegistry toolRegistry) {
        this.positionService = positionService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("modify_locations_batch", this::execute);
        log.info("[ModifyLocationsBatchTool] 已注册");
    }

    @Override
    public String getName() {
        return "modify_locations_batch";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("modify_locations_batch");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("modify_locations_batch");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    JSONArray items = args.get("items") instanceof JSONArray
                            ? (JSONArray) args.get("items")
                            : null;

                    if (items == null || items.isEmpty()) {
                        return "{\"error\": \"items 数组不能为空\"}";
                    }

                    JSONObject resp = new JSONObject();
                    JSONArray successList = new JSONArray();
                    JSONArray failList = new JSONArray();

                    for (int i = 0; i < items.size(); i++) {
                        JSONObject item = items.getJSONObject(i);
                        String locationCode = item.getStr("locationCode");
                        if (locationCode == null || locationCode.trim().isEmpty()) {
                            JSONObject fail = new JSONObject();
                            fail.set("index", i);
                            fail.set("reason", "locationCode 为空");
                            failList.add(fail);
                            continue;
                        }
                        locationCode = locationCode.trim();

                        try {
                            Position pos = positionService.getPosition(locationCode);
                            if (pos == null) {
                                JSONObject fail = new JSONObject();
                                fail.set("locationCode", locationCode);
                                fail.set("reason", "库位不存在");
                                failList.add(fail);
                                continue;
                            }

                            String action = item.getStr("action", "setState").trim();

                            switch (action) {
                                case "setState": {
                                    if (pos.getState() == PositionState.LOCKED) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "库位被锁定，请先 forceUnlock");
                                        failList.add(fail);
                                        continue;
                                    }
                                    String stateStr = item.getStr("newState");
                                    if (stateStr == null || stateStr.isEmpty()) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "newState 必填");
                                        failList.add(fail);
                                        continue;
                                    }
                                    PositionState newState = PositionState.valueOf(stateStr);
                                    if (!pos.getZoneType().isValidState(newState)) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "区域不允许该状态");
                                        failList.add(fail);
                                        continue;
                                    }
                                    positionService.updateState(locationCode, newState);
                                    break;
                                }
                                case "forceUnlock": {
                                    if (pos.getState() != PositionState.LOCKED) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "当前状态非LOCKED，无需解锁");
                                        failList.add(fail);
                                        continue;
                                    }
                                    positionService.forceUnlock(locationCode);
                                    break;
                                }
                                case "setZone": {
                                    if (pos.getState() == PositionState.LOCKED) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "库位被锁定");
                                        failList.add(fail);
                                        continue;
                                    }
                                    String zoneStr = item.getStr("newZone");
                                    if (zoneStr == null || zoneStr.isEmpty()) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "newZone 必填");
                                        failList.add(fail);
                                        continue;
                                    }
                                    if (!positionService.updateZoneType(locationCode, ZoneType.fromCode(zoneStr))) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "区域切换不兼容");
                                        failList.add(fail);
                                        continue;
                                    }
                                    break;
                                }
                                case "bindRack": {
                                    if (positionService.bindRack(locationCode) == null) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "绑定空架失败");
                                        failList.add(fail);
                                        continue;
                                    }
                                    break;
                                }
                                case "bindPallet": {
                                    String palletCode = item.getStr("palletCode");
                                    if (palletCode == null || palletCode.trim().isEmpty()) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "palletCode 必填");
                                        failList.add(fail);
                                        continue;
                                    }
                                    if (positionService.bindPallet(locationCode, palletCode.trim()) == null) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "绑定托盘失败");
                                        failList.add(fail);
                                        continue;
                                    }
                                    break;
                                }
                                case "unbindPallet": {
                                    String palletCode = item.getStr("palletCode", "");
                                    if (positionService.unbindPallet(locationCode, palletCode.isEmpty() ? null : palletCode.trim()) == null) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "解绑托盘失败");
                                        failList.add(fail);
                                        continue;
                                    }
                                    break;
                                }
                                case "unbindRack": {
                                    if (positionService.unbindRack(locationCode) == null) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("locationCode", locationCode);
                                        fail.set("reason", "解绑空架失败");
                                        failList.add(fail);
                                        continue;
                                    }
                                    break;
                                }
                                default: {
                                    JSONObject fail = new JSONObject();
                                    fail.set("locationCode", locationCode);
                                    fail.set("reason", "未知action: " + action);
                                    failList.add(fail);
                                    continue;
                                }
                            }
                            JSONObject s = new JSONObject();
                            s.set("locationCode", locationCode);
                            s.set("action", action);
                            successList.add(s);
                        } catch (Exception e) {
                            JSONObject fail = new JSONObject();
                            fail.set("locationCode", locationCode);
                            fail.set("reason", e.getMessage());
                            failList.add(fail);
                        }
                    }

                    resp.set("success", failList.isEmpty());
                    resp.set("total", items.size());
                    resp.set("successCount", successList.size());
                    resp.set("failCount", failList.size());
                    resp.set("successList", successList);
                    resp.set("failList", failList);
                    return resp.toString();
                }
        } catch (Exception e) {
            log.error("[modify_locations_batch] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
