package com.warehouse.wcs.controller;

import com.warehouse.wcs.entity.SceneConfigEntity;
import com.warehouse.wcs.model.CustomStrategy;
import com.warehouse.wcs.model.DockStrategy;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.service.config.CustomStrategyService;
import com.warehouse.wcs.service.config.SceneConfigService;
import com.warehouse.wcs.service.orchestration.StrategyChainFactory;
import com.warehouse.wcs.strategy.sdk.StrategyCapability;
import com.warehouse.wcs.strategy.sdk.StrategyMetadata;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 场景配置管理 REST API
 *
 * 提供场景的 CRUD 和激活切换功能。
 * 路径前缀：/api/scene
 */
@RestController
@RequestMapping("/api/scene")
public class SceneConfigController {

    private final SceneConfigService sceneConfigService;
    private final StrategyChainFactory strategyChainFactory;
    private final CustomStrategyService customStrategyService;

    public SceneConfigController(SceneConfigService sceneConfigService,
                                 StrategyChainFactory strategyChainFactory,
                                 CustomStrategyService customStrategyService) {
        this.sceneConfigService = sceneConfigService;
        this.strategyChainFactory = strategyChainFactory;
        this.customStrategyService = customStrategyService;
    }

    /**
     * 获取当前激活的场景
     */
    @GetMapping("/active")
    public Map<String, Object> getActiveScene() {
        SceneConfig scene = sceneConfigService.getActiveScene();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", toMap(scene));
        return result;
    }

    /**
     * 获取内置场景模板列表（供前端新建场景向导使用）
     * 前端不再需要硬编码模板数据，从此接口动态获取。
     */
    @GetMapping("/templates")
    public Map<String, Object> listTemplates() {
        List<SceneConfig> templates = sceneConfigService.listBuiltinTemplates();
        List<Map<String, Object>> list = new ArrayList<>();
        for (SceneConfig tpl : templates) {
            Map<String, Object> map = toMap(tpl);
            // 附加模板元信息
            map.put("templateType", tpl.getSceneCode()); // 模板类型标识
            map.put("icon", getTemplateIcon(tpl.getSceneCode()));
            map.put("tag", getTemplateTag(tpl.getSceneCode()));
            map.put("chips", getTemplateChips(tpl));
            list.add(map);
        }
        // 追加空白模板
        Map<String, Object> blank = toMap(SceneConfig.createStandard());
        blank.put("templateType", "blank");
        blank.put("icon", "📝");
        blank.put("tag", "自由配置");
        blank.put("sceneName", "空白场景");
        blank.put("sceneCode", "");
        blank.put("description", "从零开始自定义所有参数，无预设值");
        blank.put("chips", Arrays.asList("自由配置"));
        list.add(blank);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", list);
        return result;
    }

    private String getTemplateIcon(String code) {
        switch (code) {
            case "STANDARD": return "🏭";
            case "LATENT_ONLY": return "🤖";
            case "INBOUND_ONLY": return "📥";
            case "OUTBOUND_ONLY": return "📤";
            case "GLOBAL_DIRECT": return "🚛";
            case "DIRECT_CARRY_NO_RACK": return "🏗️";
            default: return "📦";
        }
    }

    private String getTemplateTag(String code) {
        switch (code) {
            case "STANDARD": return "推荐默认";
            case "LATENT_ONLY": return "纯潜伏";
            case "INBOUND_ONLY": return "纯入库";
            case "OUTBOUND_ONLY": return "纯出库";
            case "GLOBAL_DIRECT": return "直运";
            case "DIRECT_CARRY_NO_RACK": return "无空架";
            default: return "";
        }
    }

    private List<String> getTemplateChips(SceneConfig tpl) {
        List<String> chips = new ArrayList<>();
        if (tpl.isLatentEnabled()) chips.add("潜伏AGV");
        if (tpl.isCarryEnabled()) chips.add("搬运AGV");
        if (tpl.isInboundEnabled()) chips.add("入库");
        if (tpl.isOutboundEnabled()) chips.add("出库");
        if (tpl.isMoveEnabled()) chips.add("移库");
        chips.add(tpl.getDockStrategy().name());
        return chips;
    }

    /**
     * 获取所有场景列表（含数据库ID，供前端删除等操作使用）
     */
    @GetMapping("/list")
    public Map<String, Object> listAll() {
        List<SceneConfigEntity> entities = sceneConfigService.listAllEntities();
        SceneConfig active = sceneConfigService.getActiveScene();
        List<Map<String, Object>> list = new ArrayList<>();
        for (SceneConfigEntity entity : entities) {
            Map<String, Object> map = toMap(sceneConfigService.getByCode(entity.getSceneCode()));
            map.put("id", entity.getId());
            map.put("active", active != null && active.getSceneCode().equals(entity.getSceneCode()));
            list.add(map);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", list);
        return result;
    }

    /**
     * 按ID获取场景详情
     */
    @GetMapping("/{id}")
    public Map<String, Object> getById(@PathVariable Long id) {
        SceneConfig scene = sceneConfigService.getById(id);
        Map<String, Object> result = new LinkedHashMap<>();
        if (scene == null) {
            result.put("success", false);
            result.put("message", "场景不存在: " + id);
        } else {
            result.put("success", true);
            result.put("data", toMap(scene));
        }
        return result;
    }

    /**
     * 激活指定场景（按ID）
     */
    @PostMapping("/activate/{id}")
    public Map<String, Object> activateScene(@PathVariable Long id) {
        SceneConfig scene = sceneConfigService.activateScene(id);
        Map<String, Object> result = new LinkedHashMap<>();
        if (scene == null) {
            result.put("success", false);
            result.put("message", "激活失败: 场景不存在");
        } else {
            result.put("success", true);
            result.put("message", "场景已切换: " + scene.getSceneName());
            result.put("data", toMap(scene));
        }
        return result;
    }

    /**
     * 激活指定场景（按编码）
     */
    @PostMapping("/activateByCode")
    public Map<String, Object> activateByCode(@RequestBody Map<String, String> body) {
        String sceneCode = body.get("sceneCode");
        if (sceneCode == null || sceneCode.isEmpty()) {
            throw new IllegalArgumentException("缺少必要字段: sceneCode");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            SceneConfig scene = sceneConfigService.activateSceneByCode(sceneCode);
            if (scene == null) {
                result.put("success", false);
                result.put("message", "激活失败: 场景编码不存在 - " + sceneCode);
            } else {
                result.put("success", true);
                result.put("message", "场景已切换: " + scene.getSceneName());
                result.put("data", toMap(scene));
            }
        } catch (IllegalStateException e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    /**
     * 保存或更新场景配置
     */
    @PostMapping("/save")
    public Map<String, Object> saveScene(@RequestBody Map<String, Object> body) {
        SceneConfig scene = fromMap(body);
        SceneConfig saved = sceneConfigService.saveOrUpdate(scene);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "场景配置已保存: " + saved.getSceneName());
        result.put("data", toMap(saved));
        return result;
    }

    /**
     * 删除场景
     */
    @PostMapping("/delete/{id}")
    public Map<String, Object> deleteScene(@PathVariable Long id) {
        boolean ok = sceneConfigService.deleteScene(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", ok);
        result.put("message", ok ? "场景已删除" : "删除失败（场景不存在或为当前激活场景）");
        return result;
    }

    /**
     * 获取所有已注册的策略元信息（含内置 + 自定义）
     * 返回结构化数据供前端展示策略名称、描述、步骤数、AGV类型等。
     */
    @GetMapping("/strategies")
    public Map<String, Object> listStrategies() {
        Set<String> names = strategyChainFactory.getRegisteredStrategyNames();
        List<Map<String, Object>> strategyList = new ArrayList<>();

        for (String name : names) {
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("name", name);
            meta.put("isBuiltin", !name.startsWith("My") && !name.startsWith("Custom"));

            // 尝试从插件策略注解获取元信息
            StrategyMetadata pluginMeta = strategyChainFactory.getStrategyMetadata(name);
            if (pluginMeta != null) {
                meta.put("displayName", pluginMeta.displayName());
                meta.put("description", pluginMeta.description());
                meta.put("group", pluginMeta.group());
                meta.put("isPlugin", true);
                meta.put("isBuiltin", "builtin".equals(pluginMeta.group()));
            }

            // 尝试从自定义策略表获取元信息
            if (customStrategyService != null) {
                try {
                    CustomStrategy cs = customStrategyService.getByName(name);
                    if (cs != null) {
                        meta.putIfAbsent("displayName", cs.getDisplayName());
                        meta.putIfAbsent("description", cs.getDescription());
                        meta.put("taskType", cs.getTaskType());
                        meta.put("stepCount", cs.getSteps() != null ? cs.getSteps().size() : 0);
                        // 推断 AGV 类型
                        meta.put("agvTypes", inferAgvTypes(cs));
                        // 步骤详情（供前端查看逻辑）
                        meta.put("steps", buildStepInfo(cs));
                    }
                } catch (Exception ignored) { }
            }

            // 补充策略能力信息（AGV 需求等）
            StrategyCapability cap = strategyChainFactory.getStrategyCapability(name);
            if (cap != null) {
                meta.putIfAbsent("taskType", cap.taskType);
                meta.putIfAbsent("stepCount", cap.stepCount);
                meta.put("needsLatent", cap.needsLatent);
                meta.put("needsCarry", cap.needsCarry);
                meta.put("needsDock", cap.needsDock);
                if (!meta.containsKey("agvTypes") || "".equals(meta.get("agvTypes"))) {
                    List<String> agvList = new ArrayList<>();
                    if (cap.needsLatent) agvList.add("潜伏AGV");
                    if (cap.needsCarry) agvList.add("搬运AGV");
                    meta.put("agvTypes", String.join("+", agvList));
                }
            }

            // 兜底：确保必填字段有值
            meta.putIfAbsent("displayName", name);
            meta.putIfAbsent("description", "");
            meta.putIfAbsent("taskType", "");
            meta.putIfAbsent("stepCount", 0);
            meta.putIfAbsent("agvTypes", "");
            meta.putIfAbsent("needsLatent", false);
            meta.putIfAbsent("needsCarry", false);
            meta.putIfAbsent("needsDock", false);

            strategyList.add(meta);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", strategyList);
        return result;
    }

    /**
     * 校验场景配置的完整性和兼容性。
     * 保存前调用，返回所有警告和错误信息。
     */
    @PostMapping("/validate")
    public Map<String, Object> validateScene(@RequestBody Map<String, Object> body) {
        boolean latentEnabled = getBool(body, "latentEnabled", true);
        boolean carryEnabled = getBool(body, "carryEnabled", true);
        DockStrategy dockStrategy = DockStrategy.fromOrDefault((String) body.get("dockStrategy"));
        List<String> inboundChain = castToList(body.get("inboundStrategyChain"));
        List<String> outboundChain = castToList(body.get("outboundStrategyChain"));
        List<String> replenishChain = castToList(body.get("replenishStrategyChain"));
        List<String> moveChain = castToList(body.get("moveStrategyChain"));
        boolean inboundEnabled = getBool(body, "inboundEnabled", true);
        boolean outboundEnabled = getBool(body, "outboundEnabled", true);
        boolean replenishEnabled = getBool(body, "replenishEnabled", false);
        boolean moveEnabled = getBool(body, "moveEnabled", true);

        List<Map<String, String>> allIssues = new ArrayList<>();

        // 1. 策略链兼容性校验
        addChainIssues(allIssues, "入库策略链", inboundChain, latentEnabled, carryEnabled);
        addChainIssues(allIssues, "出库策略链", outboundChain, latentEnabled, carryEnabled);
        addChainIssues(allIssues, "补空架策略链", replenishChain, latentEnabled, carryEnabled);
        addChainIssues(allIssues, "移库策略链", moveChain, latentEnabled, carryEnabled);

        // 2. 任务开关与策略链一致性校验
        if (inboundEnabled && (inboundChain == null || inboundChain.isEmpty())) {
            addIssue(allIssues, "入库", "入库已启用但策略链为空，入库任务将无法执行", "warning");
        }
        if (outboundEnabled && (outboundChain == null || outboundChain.isEmpty())) {
            addIssue(allIssues, "出库", "出库已启用但策略链为空，出库任务将无法执行", "warning");
        }
        if (replenishEnabled && (replenishChain == null || replenishChain.isEmpty())) {
            addIssue(allIssues, "补空架", "补空架已启用但策略链为空，补空架任务将无法执行", "warning");
        }
        if (moveEnabled && (moveChain == null || moveChain.isEmpty())) {
            addIssue(allIssues, "移库", "移库已启用但策略链为空，移库任务将无法执行", "warning");
        }

        // 3. 策略名有效性校验
        Set<String> validNames = strategyChainFactory.getRegisteredStrategyNames();
        validateStrategyNames(allIssues, "入库", inboundChain, validNames);
        validateStrategyNames(allIssues, "出库", outboundChain, validNames);
        validateStrategyNames(allIssues, "补空架", replenishChain, validNames);
        validateStrategyNames(allIssues, "移库", moveChain, validNames);

        // 4. dockStrategy 与策略链兼容性校验
        validateDockStrategyCompatibility(allIssues, dockStrategy, inboundChain, "入库策略链");
        validateDockStrategyCompatibility(allIssues, dockStrategy, outboundChain, "出库策略链");
        validateDockStrategyCompatibility(allIssues, dockStrategy, replenishChain, "补空架策略链");
        validateDockStrategyCompatibility(allIssues, dockStrategy, moveChain, "移库策略链");

        // 5. dockStrategy 与 AGV 配置一致性校验
        if (dockStrategy.isNoDock() && !latentEnabled) {
            addIssue(allIssues, "NO_DOCK", "无接驳位场景必须启用潜伏AGV（潜伏AGV顶升搬运直达存储区）", "error");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("issues", allIssues);
        result.put("errorCount", allIssues.stream().filter(i -> "error".equals(i.get("severity"))).count());
        result.put("warningCount", allIssues.stream().filter(i -> "warning".equals(i.get("severity"))).count());
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<String> castToList(Object obj) {
        if (obj instanceof List) return (List<String>) obj;
        return null;
    }

    private void addChainIssues(List<Map<String, String>> allIssues, String chainLabel,
                                 List<String> chain, boolean latentEnabled, boolean carryEnabled) {
        if (chain == null || chain.isEmpty()) return;
        List<Map<String, String>> issues = strategyChainFactory.validateChainCompatibility(
                chain, latentEnabled, carryEnabled);
        for (Map<String, String> issue : issues) {
            Map<String, String> enriched = new LinkedHashMap<>(issue);
            enriched.put("chain", chainLabel);
            allIssues.add(enriched);
        }
    }

    private void addIssue(List<Map<String, String>> allIssues, String target, String reason, String severity) {
        Map<String, String> issue = new LinkedHashMap<>();
        issue.put("strategy", target);
        issue.put("reason", reason);
        issue.put("severity", severity);
        allIssues.add(issue);
    }

    private void validateStrategyNames(List<Map<String, String>> allIssues, String label,
                                        List<String> chain, Set<String> validNames) {
        if (chain == null || chain.isEmpty()) return;
        for (String name : chain) {
            if (!validNames.contains(name)) {
                Map<String, String> issue = new LinkedHashMap<>();
                issue.put("strategy", name);
                issue.put("chain", label + "策略链");
                issue.put("reason", "策略 '" + name + "' 未注册，运行时将被跳过");
                issue.put("severity", "error");
                allIssues.add(issue);
            }
        }
    }

    /**
     * 校验 dockStrategy 与策略链的兼容性。
     * <p>
     * NORMAL  - 策略链中不应有纯直运策略(DirectCarry*, NoDock*), 因为 NORMAL 期望两段式经接驳位
     * SKIP    - 策略链中不应有依赖接驳位的策略(NormalInbound, Outbound 等), 因为 SKIP 跳过接驳位
     * NO_DOCK - 策略链中不应有依赖接驳位的策略, 且不应有搬运AGV策略(纯潜伏场景)
     */
    private void validateDockStrategyCompatibility(List<Map<String, String>> allIssues, 
                                                     DockStrategy dockStrategy, List<String> chain, String chainLabel) {
        if (chain == null || chain.isEmpty()) return;
        
        boolean isSkip = dockStrategy.isSkipDock();
        boolean isNoDock = dockStrategy.isNoDock();
        if (!isSkip && !isNoDock) return; // NORMAL 模式不额外校验

        for (String name : chain) {
            StrategyCapability cap = strategyChainFactory.getStrategyCapability(name);
            if (cap == null) continue;
            
            if (isNoDock && cap.needsDock) {
                addIssue(allIssues, name, "[" + chainLabel + "] 策略 '" + name + "' 需要接驳位，但 dockStrategy=NO_DOCK（无接驳位仓库）", "error");
            } else if (isSkip && cap.needsDock) {
                addIssue(allIssues, name, "[" + chainLabel + "] 策略 '" + name + "' 需要接驳位，但 dockStrategy=SKIP（跳过接驳位）", "error");
            }
            
            if (isNoDock && cap.needsCarry) {
                addIssue(allIssues, name, "[" + chainLabel + "] 策略 '" + name + "' 需要搬运AGV，但 dockStrategy=NO_DOCK 仅支持潜伏AGV", "warning");
            }
        }
    }

    /** 从自定义策略步骤中推断使用的 AGV 类型 */
    private String inferAgvTypes(CustomStrategy cs) {
        if (cs.getSteps() == null || cs.getSteps().isEmpty()) return "";
        Set<String> types = new LinkedHashSet<>();
        for (CustomStrategy.StepDef step : cs.getSteps()) {
            if (step.getStepType() != null) types.add(step.getStepType());
        }
        return String.join("+", types);
    }

    /** 将自定义策略步骤转为前端可渲染的简略信息 */
    private List<Map<String, Object>> buildStepInfo(CustomStrategy cs) {
        if (cs.getSteps() == null) return Collections.emptyList();
        List<Map<String, Object>> steps = new ArrayList<>();
        for (CustomStrategy.StepDef def : cs.getSteps()) {
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("stepNo", def.getStepNo());
            s.put("stepType", def.getStepType());
            s.put("fromZone", def.getFromZone());
            s.put("fromExpect", def.getFromExpect());
            s.put("fromAfter", def.getFromAfter());
            s.put("toZone", def.getToZone());
            s.put("toExpect", def.getToExpect());
            s.put("toAfter", def.getToAfter());
            s.put("label", def.getLabel());
            steps.add(s);
        }
        return steps;
    }

    // ==================== 模型转换 ====================

    private Map<String, Object> toMap(SceneConfig scene) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("sceneCode", scene.getSceneCode());
        map.put("sceneName", scene.getSceneName());
        map.put("description", scene.getDescription());
        map.put("latentEnabled", scene.isLatentEnabled());
        map.put("carryEnabled", scene.isCarryEnabled());
        map.put("inboundEnabled", scene.isInboundEnabled());
        map.put("outboundEnabled", scene.isOutboundEnabled());
        map.put("moveEnabled", scene.isMoveEnabled());
        map.put("replenishEnabled", scene.isReplenishEnabled());
        map.put("inboundStrategyChain", scene.getInboundStrategyChain());
        map.put("outboundStrategyChain", scene.getOutboundStrategyChain());
        map.put("replenishStrategyChain", scene.getReplenishStrategyChain());
        map.put("moveStrategyChain", scene.getMoveStrategyChain());
        map.put("directAisles", scene.getDirectAisles());
        map.put("globalDirect", scene.isGlobalDirect());
        map.put("dockStrategy", scene.getDockStrategy().name());
        map.put("replenishAutoStart", scene.isReplenishAutoStart());
        map.put("replenishThreshold", scene.getReplenishThreshold());
        map.put("replenishIntervalSec", scene.getReplenishIntervalSec());
        map.put("orderPoolEnabled", scene.isOrderPoolEnabled());
        map.put("accumulationSeconds", scene.getAccumulationSeconds());
        map.put("maxActiveChannels", scene.getMaxActiveChannels());
        map.put("aislePriorityEnabled", scene.isAislePriorityEnabled());
        map.put("aislePriorityMaxWaitMs", scene.getAislePriorityMaxWaitMs());
        map.put("hotAisleEnabled", scene.isHotAisleEnabled());
        map.put("highPriorityAisles", scene.getHighPriorityAisles());
        map.put("hotAisleBoostFactor", scene.getHotAisleBoostFactor());
        map.put("taskFlowRules", scene.getTaskFlowRules());
        map.put("inboundTaskLabels", scene.getInboundTaskLabels());
        return map;
    }

    @SuppressWarnings("unchecked")
    private SceneConfig fromMap(Map<String, Object> body) {
        return SceneConfig.builder()
                .sceneCode((String) body.get("sceneCode"))
                .sceneName((String) body.get("sceneName"))
                .description((String) body.get("description"))
                .latentEnabled(getBool(body, "latentEnabled", true))
                .carryEnabled(getBool(body, "carryEnabled", true))
                .inboundEnabled(getBool(body, "inboundEnabled", true))
                .outboundEnabled(getBool(body, "outboundEnabled", true))
                .moveEnabled(getBool(body, "moveEnabled", true))
                .replenishEnabled(getBool(body, "replenishEnabled", true))
                .inboundStrategyChain((List<String>) body.getOrDefault("inboundStrategyChain", new ArrayList<>()))
                .outboundStrategyChain((List<String>) body.getOrDefault("outboundStrategyChain", new ArrayList<>()))
                .replenishStrategyChain((List<String>) body.getOrDefault("replenishStrategyChain", new ArrayList<>()))
                .moveStrategyChain((List<String>) body.getOrDefault("moveStrategyChain", new ArrayList<>()))
                .directAisles((String) body.getOrDefault("directAisles", ""))
                .globalDirect(getBool(body, "globalDirect", false))
                .dockStrategy(DockStrategy.fromOrDefault((String) body.get("dockStrategy")))
                .replenishAutoStart(getBool(body, "replenishAutoStart", false))
                .replenishThreshold(getInt(body, "replenishThreshold", 3))
                .replenishIntervalSec(getInt(body, "replenishIntervalSec", 30))
                .orderPoolEnabled(getBool(body, "orderPoolEnabled", true))
                .accumulationSeconds(getInt(body, "accumulationSeconds", 300))
                .maxActiveChannels(getInt(body, "maxActiveChannels", 1))
                .aislePriorityEnabled(getBool(body, "aislePriorityEnabled", false))
                .aislePriorityMaxWaitMs(getLong(body, "aislePriorityMaxWaitMs", 600000L))
                .hotAisleEnabled(getBool(body, "hotAisleEnabled", false))
                .highPriorityAisles((String) body.getOrDefault("highPriorityAisles", ""))
                .hotAisleBoostFactor(getInt(body, "hotAisleBoostFactor", 2))
                .taskFlowRules((String) body.getOrDefault("taskFlowRules", "{}"))
                .inboundTaskLabels((String) body.getOrDefault("inboundTaskLabels", "{}"))
                .build();
    }

    private boolean getBool(Map<String, Object> map, String key, boolean def) {
        Object v = map.get(key);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof String) return Boolean.parseBoolean((String) v);
        return def;
    }

    private int getInt(Map<String, Object> map, String key, int def) {
        Object v = map.get(key);
        if (v instanceof Number) return ((Number) v).intValue();
        if (v instanceof String) {
            try { return Integer.parseInt((String) v); } catch (NumberFormatException ignored) {}
        }
        return def;
    }

    private long getLong(Map<String, Object> map, String key, long def) {
        Object v = map.get(key);
        if (v instanceof Number) return ((Number) v).longValue();
        if (v instanceof String) {
            try { return Long.parseLong((String) v); } catch (NumberFormatException ignored) {}
        }
        return def;
    }

    // ==================== 场景对比 ====================

    /**
     * 对比两个场景的差异
     *
     * @param codeA 场景A编码
     * @param codeB 场景B编码
     */
    @GetMapping("/compare")
    public Map<String, Object> compareScenes(@RequestParam String codeA, @RequestParam String codeB) {
        SceneConfig sceneA = sceneConfigService.getByCode(codeA);
        SceneConfig sceneB = sceneConfigService.getByCode(codeB);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);

        if (sceneA == null) {
            result.put("success", false);
            result.put("message", "场景A不存在: " + codeA);
            return result;
        }
        if (sceneB == null) {
            result.put("success", false);
            result.put("message", "场景B不存在: " + codeB);
            return result;
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sceneA", toMap(sceneA));
        data.put("sceneB", toMap(sceneB));

        List<Map<String, Object>> diffs = new ArrayList<>();
        Map<String, Object> summary = new LinkedHashMap<>();

        // 逐字段对比
        compareField(diffs, "场景名称", sceneA.getSceneName(), sceneB.getSceneName());
        compareField(diffs, "描述", sceneA.getDescription(), sceneB.getDescription());
        compareField(diffs, "潜伏AGV", sceneA.isLatentEnabled(), sceneB.isLatentEnabled());
        compareField(diffs, "搬运AGV", sceneA.isCarryEnabled(), sceneB.isCarryEnabled());
        compareField(diffs, "入库开关", sceneA.isInboundEnabled(), sceneB.isInboundEnabled());
        compareField(diffs, "出库开关", sceneA.isOutboundEnabled(), sceneB.isOutboundEnabled());
        compareField(diffs, "移库开关", sceneA.isMoveEnabled(), sceneB.isMoveEnabled());
        compareField(diffs, "补空架开关", sceneA.isReplenishEnabled(), sceneB.isReplenishEnabled());

        // 策略链对比
        compareListField(diffs, "入库策略链", sceneA.getInboundStrategyChain(), sceneB.getInboundStrategyChain());
        compareListField(diffs, "出库策略链", sceneA.getOutboundStrategyChain(), sceneB.getOutboundStrategyChain());
        compareListField(diffs, "补空架策略链", sceneA.getReplenishStrategyChain(), sceneB.getReplenishStrategyChain());
        compareListField(diffs, "移库策略链", sceneA.getMoveStrategyChain(), sceneB.getMoveStrategyChain());

        compareField(diffs, "直运巷道", sceneA.getDirectAisles(), sceneB.getDirectAisles());
        compareField(diffs, "全域直运", sceneA.isGlobalDirect(), sceneB.isGlobalDirect());
        compareField(diffs, "接驳位策略", sceneA.getDockStrategy(), sceneB.getDockStrategy());

        compareField(diffs, "自动补空架", sceneA.isReplenishAutoStart(), sceneB.isReplenishAutoStart());
        compareField(diffs, "补空架阈值", sceneA.getReplenishThreshold(), sceneB.getReplenishThreshold());
        compareField(diffs, "补空架间隔(秒)", sceneA.getReplenishIntervalSec(), sceneB.getReplenishIntervalSec());

        compareField(diffs, "蓄单池开关", sceneA.isOrderPoolEnabled(), sceneB.isOrderPoolEnabled());
        compareField(diffs, "蓄单时长(秒)", sceneA.getAccumulationSeconds(), sceneB.getAccumulationSeconds());
        compareField(diffs, "最大活跃通道", sceneA.getMaxActiveChannels(), sceneB.getMaxActiveChannels());

        compareField(diffs, "巷道优先调度", sceneA.isAislePriorityEnabled(), sceneB.isAislePriorityEnabled());
        compareField(diffs, "巷道优先最大等待(ms)", sceneA.getAislePriorityMaxWaitMs(), sceneB.getAislePriorityMaxWaitMs());

        compareField(diffs, "热力巷道开关", sceneA.isHotAisleEnabled(), sceneB.isHotAisleEnabled());
        compareField(diffs, "热力巷道列表", sceneA.getHighPriorityAisles(), sceneB.getHighPriorityAisles());
        compareField(diffs, "热力倍率", sceneA.getHotAisleBoostFactor(), sceneB.getHotAisleBoostFactor());

        summary.put("totalFields", 26);
        summary.put("diffCount", diffs.size());
        summary.put("sameCount", 26 - diffs.size());

        data.put("diffs", diffs);
        data.put("summary", summary);
        result.put("data", data);
        return result;
    }

    private void compareField(List<Map<String, Object>> diffs, String label, Object a, Object b) {
        String sa = a == null ? "(空)" : String.valueOf(a);
        String sb = b == null ? "(空)" : String.valueOf(b);
        if (!sa.equals(sb)) {
            Map<String, Object> diff = new LinkedHashMap<>();
            diff.put("field", label);
            diff.put("valueA", a);
            diff.put("valueB", b);
            diff.put("type", "value");
            diffs.add(diff);
        }
    }

    private void compareListField(List<Map<String, Object>> diffs, String label, List<String> a, List<String> b) {
        String sa = a == null || a.isEmpty() ? "(空)" : String.join(", ", a);
        String sb = b == null || b.isEmpty() ? "(空)" : String.join(", ", b);
        if (!sa.equals(sb)) {
            Map<String, Object> diff = new LinkedHashMap<>();
            diff.put("field", label);
            diff.put("valueA", a);
            diff.put("valueB", b);
            diff.put("type", "list");
            diffs.add(diff);
        }
    }
}
