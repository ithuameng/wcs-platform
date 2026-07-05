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
 * add_location 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class AddLocationTool implements AiTool {
    private final PositionService positionService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(AddLocationTool.class);

    public AddLocationTool(PositionService positionService, ToolRegistry toolRegistry) {
        this.positionService = positionService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("add_location", this::execute);
        log.info("[AddLocationTool] 已注册");
    }

    @Override
    public String getName() {
        return "add_location";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("add_location");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("add_location");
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

                    // 检查是否已存在
                    Position existing = positionService.getPosition(locationCode);
                    if (existing != null) {
                        return "{\"error\": \"库位 '" + locationCode + "' 已存在，不能重复添加\"}";
                    }

                    String zoneTypeStr = args.getStr("zoneType", "INBOUND_BUFFER");
                    ZoneType zoneType;
                    try {
                        zoneType = ZoneType.fromCode(zoneTypeStr);
                    } catch (IllegalArgumentException e) {
                        return "{\"error\": \"无效的区域类型: " + zoneTypeStr + "，可选: INBOUND_BUFFER/OUTBOUND_BUFFER/OUTBOUND_BUFFER_RESERVED/DOCK/STORAGE\"}";
                    }

                    String aisleCode = args.getStr("aisleCode", "-");
                    String stateStr = args.getStr("state", "FREE");
                    PositionState state;
                    try {
                        state = PositionState.valueOf(stateStr);
                    } catch (IllegalArgumentException e) {
                        return "{\"error\": \"无效的状态: " + stateStr + "，可选: FREE/HAS_RACK/HAS_RACK_GOODS\"}";
                    }

                    // 校验区域是否允许此状态
                    if (!zoneType.isValidState(state)) {
                        return "{\"error\": \"区域 " + zoneType.getDesc() + " 不允许状态 " + state.getDesc() + "\"}";
                    }

                    Integer rowNo = args.getInt("rowNo");
                    Integer columnNo = args.getInt("columnNo");
                    Integer layerNo = args.getInt("layerNo");

                    Position pos = new Position(locationCode, zoneType, state, aisleCode, rowNo, columnNo, layerNo);
                    try {
                        positionService.addPosition(pos);
                        JSONObject resp = new JSONObject();
                        resp.set("success", true);
                        resp.set("message", "库位已添加: " + locationCode);
                        resp.set("locationCode", locationCode);
                        resp.set("zoneType", zoneType.getDesc());
                        resp.set("state", state.getDesc());
                        resp.set("aisleCode", aisleCode);
                        return resp.toString();
                    } catch (Exception e) {
                        log.error("添加库位失败: {}", locationCode, e);
                        return "{\"error\": \"添加库位异常: " + e.getMessage() + "\"}";
                    }
                }
        } catch (Exception e) {
            log.error("[add_location] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
