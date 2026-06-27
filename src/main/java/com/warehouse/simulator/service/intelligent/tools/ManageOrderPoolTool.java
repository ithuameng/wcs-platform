package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.PooledOrder;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.pool.OrderPoolService;
import com.warehouse.simulator.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * manage_order_pool 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class ManageOrderPoolTool implements AiTool {
    private final OrderPoolService orderPoolService;
    private final PositionService positionService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ManageOrderPoolTool.class);

    public ManageOrderPoolTool(OrderPoolService orderPoolService, PositionService positionService, ToolRegistry toolRegistry) {
        this.orderPoolService = orderPoolService;
        this.positionService = positionService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("manage_order_pool", this::execute);
        log.info("[ManageOrderPoolTool] 已注册");
    }

    @Override
    public String getName() {
        return "manage_order_pool";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("manage_order_pool");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("manage_order_pool");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String action = args.getStr("action");
                    if (action == null || action.trim().isEmpty()) {
                        return "{\"error\": \"action 不能为空，可选: add_order/cancel_order/clear_all\"}";
                    }
                    action = action.trim();

                    try {
                        switch (action) {
                            case "add_order": {
                                String taskNo = args.getStr("taskNo");
                                String taskType = args.getStr("taskType");
                                String fromCode = args.getStr("fromCode", "");
                                String toCode = args.getStr("toCode", "");
                                String aisleCode = args.getStr("aisleCode", "");
                                if (taskNo == null || taskNo.trim().isEmpty()) return "{\"error\": \"taskNo 必填\"}";
                                if (taskType == null || taskType.trim().isEmpty()) return "{\"error\": \"taskType 必填\"}";
                                if (fromCode.isEmpty()) return "{\"error\": \"fromCode 必填\"}";
                                taskNo = taskNo.trim();
                                taskType = taskType.trim();

                                // 自动推导巷道
                                if (aisleCode.isEmpty()) {
                                    aisleCode = positionService.getAisleCode(fromCode);
                                    if (aisleCode == null || aisleCode.isEmpty()) {
                                        aisleCode = positionService.getAisleCode(toCode);
                                    }
                                    if (aisleCode == null || aisleCode.isEmpty()) aisleCode = "-";
                                }
                                // 出库时 toCode 可选
                                if ("OUTBOUND".equals(taskType) && toCode.isEmpty()) {
                                    toCode = null;
                                }

                                PooledOrder order = new PooledOrder(taskNo, taskType, fromCode, toCode, aisleCode, 99);
                                boolean ok = orderPoolService.addOrder(order);
                                JSONObject resp = new JSONObject();
                                resp.set("success", ok);
                                if (ok) {
                                    resp.set("message", "订单已入池: " + taskNo + " (aisle=" + aisleCode + ", type=" + taskType + ")");
                                    resp.set("taskNo", taskNo);
                                    resp.set("aisleCode", aisleCode);
                                    resp.set("poolSize", orderPoolService.getCurrentSize());
                                } else {
                                    resp.set("message", "入池失败: 任务号 " + taskNo + " 可能已存在");
                                }
                                return resp.toString();
                            }
                            case "cancel_order": {
                                String taskNo = args.getStr("taskNo");
                                if (taskNo == null || taskNo.trim().isEmpty()) return "{\"error\": \"taskNo 必填\"}";
                                boolean ok = orderPoolService.cancelOrder(taskNo.trim());
                                JSONObject resp = new JSONObject();
                                resp.set("success", ok);
                                resp.set("message", ok ? "订单已取消: " + taskNo : "订单不存在或不在池中: " + taskNo);
                                return resp.toString();
                            }
                            case "clear_all": {
                                int count = orderPoolService.clearAll();
                                JSONObject resp = new JSONObject();
                                resp.set("success", true);
                                resp.set("message", "蓄单池已清空，共移除 " + count + " 个订单");
                                resp.set("count", count);
                                return resp.toString();
                            }
                            default:
                                return "{\"error\": \"未知 action: " + action + "\"}";
                        }
                    } catch (Exception e) {
                        log.error("蓄单池操作失败: action={}", action, e);
                        return "{\"error\": \"操作异常: " + e.getMessage() + "\"}";
                    }
                }
        } catch (Exception e) {
            log.error("[manage_order_pool] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
