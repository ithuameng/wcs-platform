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
 * modify_location 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class ModifyLocationTool implements AiTool {
    private final PositionService positionService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ModifyLocationTool.class);

    public ModifyLocationTool(PositionService positionService, ToolRegistry toolRegistry) {
        this.positionService = positionService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("modify_location", this::execute);
        log.info("[ModifyLocationTool] 已注册");
    }

    @Override
    public String getName() {
        return "modify_location";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("modify_location");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("modify_location");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String locationCode = args.getStr("locationCode");
                    if (locationCode == null || locationCode.trim().isEmpty()) {
                        return "{\"error\": \"locationCode 不能为空\"}";
                    }
                    locationCode = locationCode.trim();

                    String action = args.getStr("action");
                    if (action == null || action.trim().isEmpty()) {
                        return "{\"error\": \"action 不能为空，可选: setState/setZone/bindRack/bindPallet/unbindPallet/unbindRack/forceUnlock\"}";
                    }
                    action = action.trim();

                    Position pos = positionService.getPosition(locationCode);
                    if (pos == null) {
                        return "{\"error\": \"库位不存在: " + locationCode + "\"}";
                    }

                    try {
                        switch (action) {
                            case "setState": {
                                if (pos.getState() == PositionState.LOCKED) {
                                    return "{\"error\": \"库位 " + locationCode + " 已被任务锁定(LOCKED)，请先用 action=forceUnlock 解锁\"}";
                                }
                                String stateStr = args.getStr("newState");
                                if (stateStr == null || stateStr.isEmpty()) {
                                    return "{\"error\": \"action=setState 时 newState 参数必填\"}";
                                }
                                PositionState newState = PositionState.valueOf(stateStr);
                                if (!pos.getZoneType().isValidState(newState)) {
                                    return "{\"error\": \"区域 " + pos.getZoneType().getDesc() + " 不允许状态 " + newState.getDesc() + "\"}";
                                }
                                positionService.updateState(locationCode, newState);
                                break;
                            }
                            case "setZone": {
                                if (pos.getState() == PositionState.LOCKED) {
                                    return "{\"error\": \"库位 " + locationCode + " 已被任务锁定(LOCKED)，请先用 action=forceUnlock 解锁\"}";
                                }
                                String zoneStr = args.getStr("newZone");
                                if (zoneStr == null || zoneStr.isEmpty()) {
                                    return "{\"error\": \"action=setZone 时 newZone 参数必填\"}";
                                }
                                ZoneType newZone = ZoneType.fromCode(zoneStr);
                                if (!positionService.updateZoneType(locationCode, newZone)) {
                                    return "{\"error\": \"更新区域失败: 新区域 " + newZone.getDesc() + " 不允许当前状态 " + pos.getState().getDesc() + "\"}";
                                }
                                break;
                            }
                            case "bindRack": {
                                if (positionService.bindRack(locationCode) == null) {
                                    return "{\"error\": \"绑定空架失败: 库位 " + locationCode + " 当前状态必须是 FREE，实际=" + pos.getState().getDesc() + "\"}";
                                }
                                break;
                            }
                            case "bindPallet": {
                                String palletCode = args.getStr("palletCode");
                                if (palletCode == null || palletCode.trim().isEmpty()) {
                                    return "{\"error\": \"action=bindPallet 时 palletCode 参数必填\"}";
                                }
                                if (positionService.bindPallet(locationCode, palletCode.trim()) == null) {
                                    return "{\"error\": \"绑定托盘失败: 库位 " + locationCode + " 当前状态必须是 HAS_RACK，实际=" + pos.getState().getDesc() + "\"}";
                                }
                                break;
                            }
                            case "unbindPallet": {
                                String code = args.getStr("palletCode", "");
                                if (positionService.unbindPallet(locationCode, code.isEmpty() ? null : code.trim()) == null) {
                                    return "{\"error\": \"解绑托盘失败: 库位 " + locationCode + " 当前状态必须是 HAS_RACK_GOODS，实际=" + pos.getState().getDesc() + "\"}";
                                }
                                break;
                            }
                            case "unbindRack": {
                                if (positionService.unbindRack(locationCode) == null) {
                                    return "{\"error\": \"解绑空架失败: 库位 " + locationCode + " 当前状态必须是 HAS_RACK，实际=" + pos.getState().getDesc() + "\"}";
                                }
                                break;
                            }
                            case "forceUnlock": {
                                if (pos.getState() != PositionState.LOCKED) {
                                    return "{\"error\": \"库位 " + locationCode + " 当前状态不是 LOCKED（实际=" + pos.getState().getDesc() + "），无需强制解锁\"}";
                                }
                                positionService.forceUnlock(locationCode);
                                break;
                            }
                            default:
                                return "{\"error\": \"未知的 action: " + action + "\"}";
                        }
                    } catch (IllegalArgumentException e) {
                        return "{\"error\": \"参数错误: " + e.getMessage() + "\"}";
                    } catch (Exception e) {
                        log.error("修改库位失败: {} action={}", locationCode, action, e);
                        return "{\"error\": \"修改库位异常: " + e.getMessage() + "\"}";
                    }

                    // 重新读取确认最终状态
                    Position updated = positionService.getPosition(locationCode);
                    JSONObject resp = new JSONObject();
                    resp.set("success", true);
                    resp.set("message", "库位 " + locationCode + " 操作成功: " + action);
                    resp.set("locationCode", locationCode);
                    resp.set("action", action);
                    if (updated != null) {
                        resp.set("currentState", updated.getState().getDesc());
                        resp.set("currentZone", updated.getZoneType().getDesc());
                        resp.set("palletCode", updated.getPalletCode());
                        resp.set("lockedByTask", updated.getLockedByTask());
                    }
                    return resp.toString();
                }
        } catch (Exception e) {
            log.error("[modify_location] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
