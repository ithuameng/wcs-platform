package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.Position;
import com.warehouse.simulator.model.PositionState;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * remove_location 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class RemoveLocationTool implements AiTool {
    private final PositionService positionService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(RemoveLocationTool.class);

    public RemoveLocationTool(PositionService positionService, ToolRegistry toolRegistry) {
        this.positionService = positionService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("remove_location", this::execute);
        log.info("[RemoveLocationTool] 已注册");
    }

    @Override
    public String getName() {
        return "remove_location";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("remove_location");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("remove_location");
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

                    Position pos = positionService.getPosition(locationCode);
                    if (pos == null) {
                        return "{\"error\": \"库位不存在: " + locationCode + "\"}";
                    }
                    if (pos.getState() == PositionState.LOCKED) {
                        return "{\"error\": \"库位 " + locationCode + " 已被任务锁定(LOCKED)，禁止删除。请先用 modify_location action=forceUnlock 解锁。\"}";
                    }

                    JSONObject resp = new JSONObject();
                    resp.set("locationCode", locationCode);
                    resp.set("previousState", pos.getState().getDesc());
                    resp.set("previousZone", pos.getZoneType().getDesc());

                    boolean removed = positionService.removePosition(locationCode);
                    resp.set("success", removed);
                    resp.set("message", removed ? "库位已删除: " + locationCode : "删除失败: 库位不存在");
                    return resp.toString();
                }
        } catch (Exception e) {
            log.error("[remove_location] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
