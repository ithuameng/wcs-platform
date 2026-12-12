package com.warehouse.wcs.controller;

import cn.hutool.json.JSONObject;
import com.warehouse.wcs.entity.OrchestrationGraphEntity;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.service.orchestration.graph.CompileOutcome;
import com.warehouse.wcs.service.orchestration.graph.ElGraphCodec;
import com.warehouse.wcs.service.orchestration.graph.OrchestrationGraphService;
import com.warehouse.wcs.service.orchestration.graph.PlanGraphCompiler;
import com.warehouse.wcs.service.orchestration.graph.PositionSearch;
import com.warehouse.wcs.service.task.step.StepKindDescriptor;
import com.warehouse.wcs.service.task.step.StepKindRegistry;
import com.warehouse.wcs.service.task.step.StepOps;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 编排策略图 API —— 可视化设计器产出的策略图定义的持久化与查询。
 *
 * <p>策略图落库到 t_orchestration_graph；保存/启停后 StrategyChainFactory 会
 * 按策略名解析到 {@code GraphBasedStrategy} 执行，因此「画图即策略」。</p>
 *
 * <p>响应统一为 {@code {success, data|message}}，前端 unwrap 后直接消费 data。</p>
 */
@RestController
@RequestMapping("/api/orchestration/graph")
public class OrchestrationGraphController {
    @Autowired
    private StepBuilder stepBuilder = StepBuilder.defaults();


    private static final Logger log = LoggerFactory.getLogger(OrchestrationGraphController.class);

    private final OrchestrationGraphService graphService;
    private final StepKindRegistry stepKindRegistry;

    public OrchestrationGraphController(OrchestrationGraphService graphService,
                                       StepKindRegistry stepKindRegistry) {
        this.graphService = graphService;
        this.stepKindRegistry = stepKindRegistry;
    }

    /** 策略图列表（含完整图定义，供设计器加载与总览页展示） */
    @GetMapping("/list")
    public Map<String, Object> list() {
        List<JSONObject> data = new ArrayList<>();
        for (OrchestrationGraphEntity entity : graphService.list()) {
            JSONObject definition = graphService.toDefinition(entity);
            if (definition == null) {
                definition = new JSONObject();
            }
            // 合并元信息（enabled / 节点步数统计 / 时间），保留图定义主体
            definition.putAll(graphService.toSummary(entity));
            data.add(definition);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", data);
        return result;
    }

    /**
     * 后端已注册的步骤种类（前端节点目录同步用）。
     *
     * <p>kind / 展示名 / 是否占车 / 可用运维操作全部来自 {@link StepKindRegistry}，
     * 前端 nodeCatalog 内置目录经 mergeNodeTypes() 与本接口对齐；未注册的种类不下发。</p>
     */
    @GetMapping("/node-types")
    public Map<String, Object> nodeTypes() {
        List<Map<String, Object>> data = new ArrayList<>();
        for (StepKind kind : StepKind.values()) {
            StepKindDescriptor descriptor = stepKindRegistry.descriptor(kind);
            if (descriptor == null) {
                continue;
            }
            Set<StepOps> declared = descriptor.availableOps();
            List<StepOps> sorted = declared == null ? new ArrayList<>() : new ArrayList<>(declared);
            // 按枚举声明顺序输出，保证接口结果稳定可对比
            sorted.sort(Comparator.comparingInt(StepOps::ordinal));
            List<String> ops = new ArrayList<>();
            for (StepOps op : sorted) {
                ops.add(op.name());
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("kind", descriptor.kind());
            item.put("displayName", descriptor.displayName());
            item.put("requiresVehicle", descriptor.requiresVehicle());
            item.put("availableOps", ops);
            data.add(item);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", data);
        return result;
    }

    /** 策略图详情（按图编码） */
    @GetMapping("/detail/{graphCode}")
    public Map<String, Object> detail(@PathVariable String graphCode) {
        OrchestrationGraphEntity entity = graphService.findByGraphCode(graphCode);
        Map<String, Object> result = new LinkedHashMap<>();
        if (entity == null) {
            result.put("success", false);
            result.put("message", "策略图未找到: " + graphCode);
            return result;
        }
        result.put("success", true);
        result.put("data", definitionOf(entity));
        return result;
    }

    /** 保存策略图（按 graphCode 新建或覆盖） */
    @PostMapping("/save")
    public Map<String, Object> save(@RequestBody JSONObject graph) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            OrchestrationGraphEntity saved = graphService.save(graph);
            result.put("success", true);
            result.put("message", "策略图已保存");
            result.put("data", definitionOf(saved));
        } catch (IllegalArgumentException | IllegalStateException e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        } catch (Exception e) {
            log.error("策略图保存失败", e);
            result.put("success", false);
            result.put("message", "保存失败：" + e.getMessage());
        }
        return result;
    }

    /** 删除策略图 */
    @DeleteMapping("/{graphCode}")
    public Map<String, Object> delete(@PathVariable String graphCode) {
        Map<String, Object> result = new LinkedHashMap<>();
        boolean ok = graphService.delete(graphCode);
        result.put("success", ok);
        result.put("message", ok ? "策略图已删除" : "策略图未找到: " + graphCode);
        return result;
    }

    /** 启用/停用策略图 */
    @PostMapping("/{graphCode}/enabled")
    public Map<String, Object> setEnabled(@PathVariable String graphCode,
                                          @RequestParam boolean enabled) {
        Map<String, Object> result = new LinkedHashMap<>();
        boolean ok = graphService.setEnabled(graphCode, enabled);
        result.put("success", ok);
        result.put("message", ok ? (enabled ? "策略图已启用" : "策略图已停用") : "策略图未找到: " + graphCode);
        return result;
    }

    /** 编译校验（不落库）：把图定义编译为步骤链，返回诊断与步骤预览 */
    @PostMapping("/validate")
    public Map<String, Object> validate(@RequestBody JSONObject graph) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            // 编译校验会内联展开 SUB_CHAIN 子流程：按策略名/图编码解析启用中的图，与运行期同一解析口径
            CompileOutcome outcome = PlanGraphCompiler.compile(graph, "PREVIEW", null,
                    Collections.emptyMap(), PositionSearch.preview(), graphService::resolveEnabledDefinition, stepBuilder);

            List<Map<String, Object>> diagnostics = new ArrayList<>();
            for (String error : outcome.getErrors()) {
                diagnostics.add(diagnostic("error", error));
            }
            for (String warning : outcome.getWarnings()) {
                diagnostics.add(diagnostic("warning", warning));
            }

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("ok", outcome.isOk());
            data.put("diagnostics", diagnostics);
            data.put("stepCount", outcome.getSteps().size());
            data.put("steps", stepPreviews(outcome.getSteps()));

            result.put("success", true);
            result.put("data", data);
        } catch (Exception e) {
            log.error("策略图校验失败", e);
            result.put("success", false);
            result.put("message", "校验失败：" + e.getMessage());
        }
        return result;
    }

    /** EL 文本 -> 策略图 JSON（文本视图「应用到画布」） */
    @PostMapping("/el/parse")
    public Map<String, Object> parseEl(@RequestBody JSONObject body) {
        Map<String, Object> result = new LinkedHashMap<>();
        String text = body == null ? null : body.getStr("text", body.getStr("el", null));
        try {
            JSONObject graph = ElGraphCodec.toGraph(text);
            result.put("success", true);
            result.put("data", graph);
        } catch (IllegalArgumentException | IllegalStateException e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        } catch (Exception e) {
            log.error("EL 解析失败", e);
            result.put("success", false);
            result.put("message", "EL 解析失败：" + e.getMessage());
        }
        return result;
    }

    /** 策略图 JSON -> EL 文本（文本视图「从当前图生成」） */
    @PostMapping("/el/render")
    public Map<String, Object> renderEl(@RequestBody JSONObject body) {
        Map<String, Object> result = new LinkedHashMap<>();
        JSONObject graph = body;
        if (body != null && body.getJSONObject("graph") != null) {
            graph = body.getJSONObject("graph");
        }
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("text", ElGraphCodec.toEl(graph));
            result.put("success", true);
            result.put("data", data);
        } catch (IllegalArgumentException | IllegalStateException e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        } catch (Exception e) {
            log.error("EL 渲染失败", e);
            result.put("success", false);
            result.put("message", "EL 渲染失败：" + e.getMessage());
        }
        return result;
    }

    /** EL 语法示例（文本视图占位/上手参考） */
    @GetMapping("/el/sample")
    public Map<String, Object> elSample() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("text", ElGraphCodec.sample());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", data);
        return result;
    }

    // ==================== 内部辅助 ====================

    private JSONObject definitionOf(OrchestrationGraphEntity entity) {
        JSONObject definition = graphService.toDefinition(entity);
        if (definition == null) {
            definition = new JSONObject();
        }
        definition.set("graphCode", entity.getGraphCode());
        definition.set("strategyName", entity.getStrategyName());
        definition.set("displayName", entity.getDisplayName());
        definition.set("directionCode", entity.getDirectionCode());
        definition.set("enabled", entity.getEnabled() != null && entity.getEnabled() == 1);
        return definition;
    }

    private Map<String, Object> diagnostic(String level, String message) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("level", level);
        map.put("message", message);
        return map;
    }

    private List<Map<String, Object>> stepPreviews(List<TaskStep> steps) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (TaskStep step : steps) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("stepNo", step.getStepNo());
            map.put("kind", step.getKind() == null ? null : step.getKind().name());
            map.put("vehicleClass", step.getVehicleClass());
            map.put("fromPosition", step.getFromPosition());
            map.put("toPosition", step.getToPosition());
            map.put("expectFromState", enumName(step.getExpectFromState()));
            map.put("expectToState", enumName(step.getExpectToState()));
            map.put("afterFromState", enumName(step.getAfterFromState()));
            map.put("afterToState", enumName(step.getAfterToState()));
            map.put("storageAisleCode", step.getStorageAisleCode());
            map.put("stepConfig", step.getStepConfig());
            list.add(map);
        }
        return list;
    }

    private String enumName(Object value) {
        return value instanceof Enum ? ((Enum<?>) value).name() : null;
    }
}
