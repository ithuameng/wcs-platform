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
 * remove_locations_batch 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class RemoveLocationsBatchTool implements AiTool {
    private final PositionService positionService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(RemoveLocationsBatchTool.class);

    public RemoveLocationsBatchTool(PositionService positionService, ToolRegistry toolRegistry) {
        this.positionService = positionService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("remove_locations_batch", this::execute);
        log.info("[RemoveLocationsBatchTool] 已注册");
    }

    @Override
    public String getName() {
        return "remove_locations_batch";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("remove_locations_batch");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("remove_locations_batch");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    JSONArray locationCodes = args.get("locationCodes") instanceof JSONArray
                            ? (JSONArray) args.get("locationCodes")
                            : null;

                    if (locationCodes == null || locationCodes.isEmpty()) {
                        return "{\"error\": \"locationCodes 数组不能为空\"}";
                    }

                    JSONObject resp = new JSONObject();
                    JSONArray successList = new JSONArray();
                    JSONArray failList = new JSONArray();

                    for (int i = 0; i < locationCodes.size(); i++) {
                        String locationCode = locationCodes.getStr(i);
                        if (locationCode == null || locationCode.trim().isEmpty()) continue;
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
                            if (pos.getState() == PositionState.LOCKED) {
                                JSONObject fail = new JSONObject();
                                fail.set("locationCode", locationCode);
                                fail.set("reason", "库位被锁定，无法删除");
                                failList.add(fail);
                                continue;
                            }
                            positionService.removePosition(locationCode);
                            successList.add(locationCode);
                        } catch (Exception e) {
                            JSONObject fail = new JSONObject();
                            fail.set("locationCode", locationCode);
                            fail.set("reason", e.getMessage());
                            failList.add(fail);
                        }
                    }

                    resp.set("success", failList.isEmpty());
                    resp.set("total", locationCodes.size());
                    resp.set("successCount", successList.size());
                    resp.set("failCount", failList.size());
                    resp.set("successList", successList);
                    resp.set("failList", failList);
                    return resp.toString();
                }
        } catch (Exception e) {
            log.error("[remove_locations_batch] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
