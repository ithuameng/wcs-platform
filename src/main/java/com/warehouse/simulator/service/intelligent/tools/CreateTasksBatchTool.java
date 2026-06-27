package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.position.PositionService;
import com.warehouse.simulator.service.wms.WmsTaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * create_tasks_batch 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class CreateTasksBatchTool implements AiTool {
    private final PositionService positionService;
    private final WmsTaskService wmsTaskService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(CreateTasksBatchTool.class);

    public CreateTasksBatchTool(PositionService positionService, WmsTaskService wmsTaskService, ToolRegistry toolRegistry) {
        this.positionService = positionService;
        this.wmsTaskService = wmsTaskService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("create_tasks_batch", this::execute);
        log.info("[CreateTasksBatchTool] 已注册");
    }

    @Override
    public String getName() {
        return "create_tasks_batch";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("create_tasks_batch");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("create_tasks_batch");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String taskType = args.getStr("taskType", "INBOUND");
                    JSONArray pairs = args.get("pairs") instanceof JSONArray
                            ? (JSONArray) args.get("pairs")
                            : null;

                    if (pairs == null || pairs.isEmpty()) {
                        return "{\"error\": \"pairs 数组不能为空\"}";
                    }

                    int maxBatch = 50;
                    if (pairs.size() > maxBatch) {
                        return "{\"error\": \"批次最多 " + maxBatch + " 条，当前 " + pairs.size() + " 条\"}";
                    }

                    JSONObject resp = new JSONObject();
                    JSONArray successList = new JSONArray();
                    JSONArray failList = new JSONArray();

                    for (int i = 0; i < pairs.size(); i++) {
                        JSONObject pair = pairs.getJSONObject(i);
                        String taskNo = pair.getStr("taskNo");
                        String fromCode = pair.getStr("fromCode", "");
                        String toCode = pair.getStr("toCode", "");
                        String aisleCode = pair.getStr("storageAisleCode", "");

                        if (taskNo == null || taskNo.trim().isEmpty()) {
                            JSONObject fail = new JSONObject();
                            fail.set("index", i);
                            fail.set("reason", "taskNo 为空");
                            failList.add(fail);
                            continue;
                        }
                        taskNo = taskNo.trim();

                        // ---- 前置校验：编码是否在数据库中存在 ----
                        JSONObject fail = null;
                        if (!fromCode.isEmpty() && positionService.getPosition(fromCode) == null) {
                            fail = new JSONObject();
                            fail.set("taskNo", taskNo);
                            fail.set("reason", "源位置编码 " + fromCode + " 在数据库中不存在！请先用 query_locations(zone_type=对应区域, detail=true) 拿到真实编码，不要自己猜测编码");
                        }
                        if (fail == null && !toCode.isEmpty() && positionService.getPosition(toCode) == null) {
                            fail = new JSONObject();
                            fail.set("taskNo", taskNo);
                            fail.set("reason", "目标位置编码 " + toCode + " 在数据库中不存在！请先用 query_locations(zone_type=对应区域, detail=true) 拿到真实编码，不要自己猜测编码");
                        }
                        if (fail != null) {
                            failList.add(fail);
                            continue;
                        }
                        // ---- 前置校验结束 ----

                        try {
                            Map<String, Object> result;
                            switch (taskType) {
                                case "INBOUND":
                                    if (fromCode.isEmpty() || toCode.isEmpty()) {
                                        fail = new JSONObject();
                                        fail.set("taskNo", taskNo);
                                        fail.set("reason", "入库任务需 fromCode 和 toCode");
                                        failList.add(fail);
                                        continue;
                                    }
                                    result = wmsTaskService.processInbound(taskNo, fromCode, toCode);
                                    break;
                                case "OUTBOUND":
                                    if (fromCode.isEmpty()) {
                                        fail = new JSONObject();
                                        fail.set("taskNo", taskNo);
                                        fail.set("reason", "出库任务需 fromCode");
                                        failList.add(fail);
                                        continue;
                                    }
                                    result = wmsTaskService.processOutbound(taskNo, fromCode);
                                    break;
                                case "MOVE":
                                    if (fromCode.isEmpty() || toCode.isEmpty()) {
                                        fail = new JSONObject();
                                        fail.set("taskNo", taskNo);
                                        fail.set("reason", "移库任务需 fromCode 和 toCode");
                                        failList.add(fail);
                                        continue;
                                    }
                                    result = wmsTaskService.processMove(taskNo, fromCode, toCode);
                                    break;
                                default:
                                    return "{\"error\": \"不支持的任务类型: " + taskType + "\"}";
                            }

                            boolean ok = result.get("success") instanceof Boolean
                                    ? (Boolean) result.get("success") : false;
                            if (ok) {
                                JSONObject s = new JSONObject();
                                s.set("taskNo", taskNo);
                                s.set("fromCode", fromCode);
                                s.set("toCode", toCode.isEmpty() ? result.getOrDefault("allocatedDock", "auto") : toCode);
                                successList.add(s);
                            } else {
                                fail = new JSONObject();
                                fail.set("taskNo", taskNo);
                                fail.set("reason", result.getOrDefault("message", "未知错误"));
                                failList.add(fail);
                            }
                        } catch (Exception e) {
                            fail = new JSONObject();
                            fail.set("taskNo", taskNo);
                            fail.set("reason", e.getMessage());
                            failList.add(fail);
                        }
                    }

                    resp.set("success", failList.isEmpty());
                    resp.set("taskType", taskType);
                    resp.set("total", pairs.size());
                    resp.set("successCount", successList.size());
                    resp.set("failCount", failList.size());
                    resp.set("successList", successList);
                    resp.set("failList", failList);
                    // 部分失败时给出明确指引
                    if (!failList.isEmpty() && !successList.isEmpty()) {
                        resp.set("[注意]重要提示", "仅需重试 failList 中的失败项！已成功的 " + successList.size()
                                + " 条不要再重复提交，否则会造成 fromCode 重复占用！");
                    }
                    return resp.toString();
                }
        } catch (Exception e) {
            log.error("[create_tasks_batch] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
