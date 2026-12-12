package com.warehouse.wcs.controller;

import com.warehouse.wcs.kernel.model.OrchestrationGraphView;
import com.warehouse.wcs.entity.SceneConfigEntity;
import com.warehouse.wcs.model.CompensationMode;
import com.warehouse.wcs.model.CompensationTarget;
import com.warehouse.wcs.model.DockStrategy;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.service.config.SceneConfigService;
import com.warehouse.wcs.service.config.SceneSeedLoader;
import com.warehouse.wcs.service.orchestration.OrchestrationStrategy;
import com.warehouse.wcs.service.orchestration.StrategyCapability;
import com.warehouse.wcs.service.orchestration.StrategyChainFactory;
import com.warehouse.wcs.service.orchestration.StrategyMetadata;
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

    public SceneConfigController(SceneConfigService sceneConfigService,
                                 StrategyChainFactory strategyChainFactory) {
        this.sceneConfigService = sceneConfigService;
        this.strategyChainFactory = strategyChainFactory;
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
            map.put("icon", SceneSeedLoader.getTemplateIcon(tpl.getSceneCode()));
            map.put("tag", SceneSeedLoader.getTemplateTag(tpl.getSceneCode()));
            map.put("chips", getTemplateChips(tpl));
            list.add(map);
        }
        // 追加空白模板
        Map<String, Object> blank = toMap(SceneConfig.empty());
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

    private List<String> getTemplateChips(SceneConfig tpl) {
        List<String> chips = new ArrayList<>();
        if (tpl.isLatentEnabled()) chips.add("潜伏AGV");
        if (tpl.isCarryEnabled()) chips.add("搬运AGV");
        if (tpl.isInboundEnabled()) chips.add("入库");
        if (tpl.isOutboundEnabled()) chips.add("出库");
        if (tpl.isMoveEnabled()) chips.add("移库");
        if (tpl.isNoRackMode()) chips.add("固定支架");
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
        scene = inheritMissingFields(scene);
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

            // 从策略注解获取元信息（策略在项目中直接开发注册）
            StrategyMetadata strategyMeta = strategyChainFactory.getStrategyMetadata(name);
            if (strategyMeta != null) {
                meta.put("displayName", strategyMeta.displayName());
                meta.put("description", strategyMeta.description());
                meta.put("group", strategyMeta.group());
                meta.put("isBuiltin", "builtin".equals(strategyMeta.group()));
                meta.put("priority", strategyMeta.priority());
            } else {
                // 图策略没有 Java 注解：显示名/描述回落到策略图定义，避免前端只看到策略标识
                OrchestrationGraphView graph = strategyChainFactory.getStrategyGraph(name);
                if (graph != null) {
                    if (graph.getDisplayName() != null && !graph.getDisplayName().trim().isEmpty()) {
                        meta.put("displayName", graph.getDisplayName().trim());
                    }
                    if (graph.getDescription() != null && !graph.getDescription().trim().isEmpty()) {
                        meta.put("description", graph.getDescription().trim());
                    }
                }
            }

            // 补充策略能力信息（AGV 需求等）
            StrategyCapability cap = strategyChainFactory.getStrategyCapability(name);
            if (cap != null) {
                meta.putIfAbsent("taskType", cap.taskType);
                meta.putIfAbsent("stepCount", cap.stepCount);
                meta.put("requiredClasses", new ArrayList<>(cap.requiredClasses));
                meta.put("needsLatent", cap.needsLatent);
                meta.put("needsCarry", cap.needsCarry);
                meta.put("needsDock", cap.needsDock);
                if (!meta.containsKey("agvTypes") || "".equals(meta.get("agvTypes"))) {
                    List<String> agvList = new ArrayList<>();
                    for (String c : cap.requiredClasses) {
                        switch (c) {
                            case "LATENT": agvList.add("潜伏AGV"); break;
                            case "CARRY":  agvList.add("搬运AGV"); break;
                            default:       agvList.add(c); break;
                        }
                    }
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
            meta.putIfAbsent("priority", 100);

            // 实现类来源：前端据此展示策略注册来源，无需再维护本地策略清单字典
            OrchestrationStrategy impl = strategyChainFactory.getStrategy(name);
            if (impl != null) {
                meta.put("className", impl.getClass().getName());
                meta.put("simpleClassName", impl.getClass().getSimpleName());
            }
            // 是否自声明能力（未声明时上方能力块被跳过，前端可据此提示"能力未注册"）
            meta.put("hasCapability", cap != null);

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
        map.put("enabledDirections", scene.getEnabledDirections());
        map.put("strategyChains", scene.getStrategyChains());
        map.put("directAisles", scene.getDirectAisles());
        map.put("globalDirect", scene.isGlobalDirect());
        map.put("dockStrategy", scene.getDockStrategy().name());
        map.put("noRackMode", scene.isNoRackMode());
        map.put("compensationMode", scene.getCompensationMode() != null
                ? scene.getCompensationMode().name() : CompensationMode.NONE.name());
        map.put("compensationTarget", scene.getCompensationTarget() != null
                ? scene.getCompensationTarget().name() : CompensationTarget.ORIGIN.name());
        map.put("replenishAutoStart", scene.isReplenishAutoStart());
        map.put("replenishThreshold", scene.getReplenishThreshold());
        map.put("replenishIntervalSec", scene.getReplenishIntervalSec());
        map.put("orderPoolEnabled", scene.isOrderPoolEnabled());
        map.put("accumulationSeconds", scene.getAccumulationSeconds());
        map.put("maxActiveChannels", scene.getMaxActiveChannels());
        map.put("maxWaitMinutes", scene.getMaxWaitMinutes());
        map.put("retryIntervalMs", scene.getRetryIntervalMs());
        map.put("timeoutCheckIntervalMs", scene.getTimeoutCheckIntervalMs());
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
                .inboundStrategyChain(parseStringList(body.get("inboundStrategyChain")))
                .outboundStrategyChain(parseStringList(body.get("outboundStrategyChain")))
                .replenishStrategyChain(parseStringList(body.get("replenishStrategyChain")))
                .moveStrategyChain(parseStringList(body.get("moveStrategyChain")))
                .enabledDirections(parseStringList(body.get("enabledDirections")))
                .strategyChains(parseChainMap(body.get("strategyChains")))
                .directAisles((String) body.getOrDefault("directAisles", ""))
                .globalDirect(getBool(body, "globalDirect", false))
                .dockStrategy(DockStrategy.fromOrDefault((String) body.get("dockStrategy")))
                .noRackMode(getBool(body, "noRackMode", false))
                .compensationMode(parseCompensationMode(body.get("compensationMode")))
                .compensationTarget(parseCompensationTarget(body.get("compensationTarget")))
                .replenishAutoStart(getBool(body, "replenishAutoStart", false))
                .replenishThreshold(getInt(body, "replenishThreshold", 3))
                .replenishIntervalSec(getInt(body, "replenishIntervalSec", 30))
                .orderPoolEnabled(getBool(body, "orderPoolEnabled", true))
                .accumulationSeconds(getInt(body, "accumulationSeconds", 300))
                .maxActiveChannels(getInt(body, "maxActiveChannels", 1))
                .maxWaitMinutes(getInt(body, "maxWaitMinutes", 30))
                .retryIntervalMs(getLong(body, "retryIntervalMs", 3000L))
                .timeoutCheckIntervalMs(getLong(body, "timeoutCheckIntervalMs", 30000L))
                .aislePriorityEnabled(getBool(body, "aislePriorityEnabled", false))
                .aislePriorityMaxWaitMs(getLong(body, "aislePriorityMaxWaitMs", 600000L))
                .hotAisleEnabled(getBool(body, "hotAisleEnabled", false))
                .highPriorityAisles((String) body.getOrDefault("highPriorityAisles", ""))
                .hotAisleBoostFactor(getInt(body, "hotAisleBoostFactor", 2))
                .taskFlowRules((String) body.get("taskFlowRules"))
                .inboundTaskLabels((String) body.get("inboundTaskLabels"))
                .build();
    }

    /**
     * 老前端或第三方调用未携带补偿字段时，继承库中原值。
     *
     * <p>否则 toEntity 会把 null 落成 NONE/ORIGIN——用户只是改个蓄单阈值，
     * 就顺手把自动补偿关掉了，属于静默降级。</p>
     */
    private SceneConfig inheritMissingFields(SceneConfig scene) {
        if (scene.getSceneCode() == null || scene.getSceneCode().isEmpty()) {
            return fillRequiredDefaults(scene);
        }
        SceneConfig existing = sceneConfigService.getByCode(scene.getSceneCode());
        if (existing == null) {
            return fillRequiredDefaults(scene);
        }
        if (scene.getCompensationMode() == null) {
            scene = scene.toBuilder().compensationMode(existing.getCompensationMode()).build();
        }
        if (scene.getCompensationTarget() == null) {
            scene = scene.toBuilder().compensationTarget(existing.getCompensationTarget()).build();
        }
        if (scene.getTaskFlowRules() == null) {
            scene = scene.toBuilder().taskFlowRules(existing.getTaskFlowRules()).build();
        }
        if (scene.getInboundTaskLabels() == null) {
            scene = scene.toBuilder().inboundTaskLabels(existing.getInboundTaskLabels()).build();
        }
        // 空集合是「用户把任务开关 / 策略链全部关闭」的显式选择，必须落库；
        // 只有完全未携带该字段（null）时才继承库中原值。若按「空即继承」处理，
        // 用户清空开关保存后重新打开会全部复原。
        if (scene.getEnabledDirections() == null) {
            scene = scene.toBuilder().enabledDirections(existing.getEnabledDirections()).build();
        }
        if (scene.getStrategyChains() == null) {
            scene = scene.toBuilder().strategyChains(existing.getStrategyChains()).build();
        }
        return fillRequiredDefaults(scene);
    }

    /** 新场景或字段均缺失时，保证不可为空的 JSON 字段有合法默认值 */
    private SceneConfig fillRequiredDefaults(SceneConfig scene) {
        SceneConfig result = scene;
        if (result.getTaskFlowRules() == null) {
            result = result.toBuilder().taskFlowRules("{}").build();
        }
        if (result.getInboundTaskLabels() == null) {
            result = result.toBuilder().inboundTaskLabels("{}").build();
        }
        if (result.getEnabledDirections() == null) {
            result = result.toBuilder().enabledDirections(new ArrayList<>()).build();
        }
        if (result.getStrategyChains() == null) {
            result = result.toBuilder().strategyChains(new LinkedHashMap<>()).build();
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<String> parseStringList(Object raw) {
        if (raw == null) return null;
        if (raw instanceof List) {
            List<String> result = new ArrayList<>();
            for (Object item : (List<Object>) raw) {
                if (item != null) result.add(String.valueOf(item));
            }
            return result;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private Map<String, List<String>> parseChainMap(Object raw) {
        if (raw == null) return null;
        if (!(raw instanceof Map)) return null;
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Map.Entry<Object, Object> entry : ((Map<Object, Object>) raw).entrySet()) {
            if (entry.getKey() == null) continue;
            result.put(String.valueOf(entry.getKey()), parseStringList(entry.getValue()));
        }
        return result;
    }

    /**
     * 解析补偿模式。未携带该字段时返回 null，由 {@link #saveScene} 继承库中原值。
     * 不能直接用默认值兜底——否则任何一次场景保存都会把库里的补偿策略静默改回 NONE。
     */
    private CompensationMode parseCompensationMode(Object raw) {
        if (raw == null || String.valueOf(raw).trim().isEmpty()) {
            return null;
        }
        return CompensationMode.fromOrDefault(String.valueOf(raw).trim().toUpperCase());
    }

    private CompensationTarget parseCompensationTarget(Object raw) {
        if (raw == null || String.valueOf(raw).trim().isEmpty()) {
            return null;
        }
        return CompensationTarget.fromOrDefault(String.valueOf(raw).trim().toUpperCase());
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

}
