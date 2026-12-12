package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.warehouse.wcs.entity.OrchestrationGraphEntity;
import com.warehouse.wcs.kernel.port.OrchestrationGraphProvider;
import com.warehouse.wcs.mapper.OrchestrationGraphMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 编排策略图仓储 —— 负责 t_orchestration_graph 的读写，以及「策略名 → 图定义」的运行期解析。
 *
 * <p>可视化设计器保存的图定义在此落库；编排时 StrategyChainFactory 按策略名查图，
 * 命中即用 {@link GraphBasedStrategy} 执行，因此无需为每个策略编写 Java 类。</p>
 *
 * <p>无数据库宿主的场景（如仅使用内存执行）会自动降级：{@link #available()} 为 false，
 * 查询返回空，写操作抛异常由调用方提示。</p>
 */
@Component
public class OrchestrationGraphService implements OrchestrationGraphProvider {

    private static final Logger log = LoggerFactory.getLogger(OrchestrationGraphService.class);

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ObjectProvider<OrchestrationGraphMapper> mapperProvider;

    /** strategyName → 启用中的图（懒加载，写操作后失效） */
    private final Map<String, OrchestrationGraphEntity> enabledByStrategy = new ConcurrentHashMap<>();

    private volatile boolean cacheLoaded = false;

    public OrchestrationGraphService(ObjectProvider<OrchestrationGraphMapper> mapperProvider) {
        this.mapperProvider = mapperProvider;
    }

    private OrchestrationGraphMapper mapper() {
        return mapperProvider.getIfAvailable();
    }

    /** 数据库是否可用 */
    public boolean available() {
        return mapper() != null;
    }

    /** 全部策略图（含停用），按启用、更新时间倒序 */
    public List<OrchestrationGraphEntity> list() {
        OrchestrationGraphMapper mapper = mapper();
        if (mapper == null) {
            return Collections.emptyList();
        }
        return mapper.selectList(new QueryWrapper<OrchestrationGraphEntity>()
                .orderByDesc("enabled")
                .orderByDesc("update_time")
                .orderByDesc("id"));
    }

    /** 按图编码查询 */
    public OrchestrationGraphEntity findByGraphCode(String graphCode) {
        OrchestrationGraphMapper mapper = mapper();
        if (mapper == null || isBlank(graphCode)) {
            return null;
        }
        return mapper.selectByGraphCode(graphCode);
    }

    /** 运行期：按策略名解析启用中的图 */
    public OrchestrationGraphEntity findEnabledByStrategyName(String strategyName) {
        OrchestrationGraphMapper mapper = mapper();
        if (mapper == null || isBlank(strategyName)) {
            return null;
        }
        if (!cacheLoaded) {
            reloadCache(mapper);
        }
        return enabledByStrategy.get(strategyName);
    }

    /** 启用中的策略名集合 */
    public Set<String> listEnabledStrategyNames() {
        OrchestrationGraphMapper mapper = mapper();
        if (mapper == null) {
            return Collections.emptySet();
        }
        if (!cacheLoaded) {
            reloadCache(mapper);
        }
        return new LinkedHashSet<>(enabledByStrategy.keySet());
    }

    private synchronized void reloadCache(OrchestrationGraphMapper mapper) {
        if (cacheLoaded) {
            return;
        }
        Map<String, OrchestrationGraphEntity> fresh = new LinkedHashMap<>();
        List<OrchestrationGraphEntity> enabled = mapper.selectList(
                new QueryWrapper<OrchestrationGraphEntity>().eq("enabled", 1));
        for (OrchestrationGraphEntity entity : enabled) {
            if (!isBlank(entity.getStrategyName())) {
                fresh.put(entity.getStrategyName(), entity);
            }
        }
        enabledByStrategy.clear();
        enabledByStrategy.putAll(fresh);
        cacheLoaded = true;
        log.debug("策略图缓存已加载：启用中 {} 个", fresh.size());
    }

    /** 使缓存失效（保存/删除/启停后调用） */
    public void invalidateCache() {
        cacheLoaded = false;
        enabledByStrategy.clear();
    }

    /**
     * 保存图定义（按 graphCode 新建或覆盖）。
     *
     * @param graph 图定义 JSON（PlanGraphDefinition）
     */
    public OrchestrationGraphEntity save(JSONObject graph) {
        OrchestrationGraphMapper mapper = requireMapper();
        String graphCode = trimToNull(graph.getStr("graphCode"));
        String strategyName = trimToNull(graph.getStr("strategyName"));
        if (graphCode == null) {
            throw new IllegalArgumentException("图编码（graphCode）不能为空");
        }
        if (strategyName == null) {
            throw new IllegalArgumentException("策略标识（strategyName）不能为空");
        }

        OrchestrationGraphEntity conflict = mapper.selectByStrategyName(strategyName);
        if (conflict != null && !graphCode.equals(conflict.getGraphCode())) {
            throw new IllegalArgumentException("策略标识「" + strategyName + "」已被其它策略占用，请更换");
        }

        OrchestrationGraphEntity entity = mapper.selectByGraphCode(graphCode);
        boolean creating = entity == null;
        if (creating) {
            entity = new OrchestrationGraphEntity();
            entity.setGraphCode(graphCode);
        }
        entity.setStrategyName(strategyName);
        entity.setDisplayName(trimToNull(graph.getStr("displayName")));
        entity.setDirectionCode(trimToNull(graph.getStr("directionCode")));
        entity.setDescription(trimToNull(graph.getStr("description")));

        Object enabled = graph.get("enabled");
        entity.setEnabled(enabled == null || Boolean.TRUE.equals(graph.getBool("enabled")) ? 1 : 0);
        entity.setPayload(graph.toString());

        // 版本快照：新建为第 1 版，覆盖保存自增 1；编排期读取到的版本随之锁定到追踪里
        int nextVersion = creating || entity.getVersion() == null ? 1 : entity.getVersion() + 1;
        entity.setVersion(nextVersion);

        if (creating) {
            mapper.insert(entity);
        } else {
            mapper.updateById(entity);
        }
        invalidateCache();
        log.info("策略图已保存：graphCode={}, strategyName={}, 版本=v{}, 新增={}",
                graphCode, strategyName, nextVersion, creating);
        return mapper.selectByGraphCode(graphCode);
    }

    /** 删除图定义 */
    public boolean delete(String graphCode) {
        OrchestrationGraphMapper mapper = requireMapper();
        if (isBlank(graphCode) || mapper.selectByGraphCode(graphCode) == null) {
            return false;
        }
        boolean ok = mapper.deleteByGraphCode(graphCode) > 0;
        if (ok) {
            invalidateCache();
            log.info("策略图已删除：graphCode={}", graphCode);
        }
        return ok;
    }

    /** 启停图定义 */
    public boolean setEnabled(String graphCode, boolean enabled) {
        OrchestrationGraphMapper mapper = requireMapper();
        if (isBlank(graphCode) || mapper.selectByGraphCode(graphCode) == null) {
            return false;
        }
        boolean ok = mapper.updateEnabled(graphCode, enabled ? 1 : 0) > 0;
        if (ok) {
            invalidateCache();
            log.info("策略图{}：graphCode={}", enabled ? "已启用" : "已停用", graphCode);
        }
        return ok;
    }

    /**
     * 解析启用中的策略图定义：按策略名优先、图编码兜底（仅接受启用中的图），返回图定义 JSON。
     *
     * <p>供 {@code SUB_CHAIN} 子流程内联展开（{@code StrategyChainFactory} 注入的
     * {@code SubChainResolver}）与设计器编译校验复用；未命中返回 null。</p>
     */
    public JSONObject resolveEnabledDefinition(String strategyNameOrGraphCode) {
        if (isBlank(strategyNameOrGraphCode)) {
            return null;
        }
        String key = strategyNameOrGraphCode.trim();
        OrchestrationGraphEntity byName = findEnabledByStrategyName(key);
        if (byName != null) {
            return toDefinition(byName);
        }
        OrchestrationGraphEntity byCode = findByGraphCode(key);
        if (byCode != null && byCode.getEnabled() != null && byCode.getEnabled() == 1) {
            return toDefinition(byCode);
        }
        return null;
    }

    /** 解析 payload 为图定义（供设计器编辑） */
    public JSONObject toDefinition(OrchestrationGraphEntity entity) {
        if (entity == null || isBlank(entity.getPayload())) {
            return null;
        }
        try {
            JSONObject definition = JSONUtil.parseObj(entity.getPayload());
            // 版本随定义回传，前端可展示"当前第几版"（payload 内未显式带版本时补上）
            if (definition.get("version") == null) {
                definition.set("version", entity.getVersion());
            }
            return definition;
        } catch (Exception e) {
            log.warn("策略图 payload 解析失败：graphCode={}, err={}", entity.getGraphCode(), e.getMessage());
            return null;
        }
    }

    /** 列表行（不含 payload，附节点统计） */
    public Map<String, Object> toSummary(OrchestrationGraphEntity entity) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("graphCode", entity.getGraphCode());
        map.put("strategyName", entity.getStrategyName());
        map.put("displayName", entity.getDisplayName());
        map.put("directionCode", entity.getDirectionCode());
        map.put("description", entity.getDescription());
        map.put("enabled", entity.getEnabled() != null && entity.getEnabled() == 1);
        map.put("version", entity.getVersion());
        map.put("nodeCount", nodeCount(entity.getPayload()));
        map.put("stepCount", stepCount(entity.getPayload()));
        map.put("updateTime", format(entity.getUpdateTime()));
        map.put("createTime", format(entity.getCreateTime()));
        return map;
    }

    /** 批量摘要 */
    public List<Map<String, Object>> toSummaries(List<OrchestrationGraphEntity> entities) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (OrchestrationGraphEntity entity : entities) {
            list.add(toSummary(entity));
        }
        return list;
    }

    private int nodeCount(String payload) {
        JSONArray nodes = nodesOf(payload);
        return nodes == null ? 0 : nodes.size();
    }

    /** 主线步骤数粗估：可产出步骤的节点数量 */
    public int stepCount(String payload) {
        return stepCount(payload, null);
    }

    /**
     * 步骤数粗估（子流程感知）：先把 {@code SUB_CHAIN} 节点按 {@code resolver} 内联展开，
     * 再统计可产出步骤的节点数量，避免引用子流程时能力推断漏算。
     *
     * @param resolver 子流程解析器；为 null 时按不展开统计
     */
    public int stepCount(String payload, SubChainResolver resolver) {
        JSONObject graph = parse(payload);
        if (graph == null) {
            return 0;
        }
        graph = expand(graph, resolver);
        JSONArray nodes = graph.getJSONArray("nodes");
        if (nodes == null) {
            return 0;
        }
        int count = 0;
        for (Object o : nodes) {
            if (!(o instanceof JSONObject)) {
                continue;
            }
            String type = ((JSONObject) o).getStr("nodeType");
            if ("VEHICLE_MOVE".equals(type) || "SIGNAL_WAIT".equals(type) || "SIGNAL_WRITE".equals(type)
                    || "CONVEYOR_MOVE".equals(type)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 从图定义推断所需车辆品类（VEHICLE_MOVE 节点的 {@code params.vehicleClass} 去重，统一大写）。
     *
     * <p>供 {@link com.warehouse.wcs.service.orchestration.StrategyChainFactory} 组装
     * {@code StrategyCapability}，让图策略也能参与场景车辆品类兼容性校验。</p>
     */
    public Set<String> requiredVehicleClasses(String payload) {
        return requiredVehicleClasses(payload, null);
    }

    /**
     * 所需车辆品类（子流程感知）：先内联展开 {@code SUB_CHAIN} 节点再统计，
     * 避免子流程里的 VEHICLE_MOVE 品类被漏算。
     *
     * @param resolver 子流程解析器；为 null 时按不展开统计
     */
    public Set<String> requiredVehicleClasses(String payload, SubChainResolver resolver) {
        Set<String> classes = new LinkedHashSet<>();
        JSONObject graph = parse(payload);
        if (graph == null) {
            return classes;
        }
        graph = expand(graph, resolver);
        JSONArray nodes = graph.getJSONArray("nodes");
        if (nodes == null) {
            return classes;
        }
        for (Object o : nodes) {
            if (!(o instanceof JSONObject)) {
                continue;
            }
            JSONObject node = (JSONObject) o;
            if (!"VEHICLE_MOVE".equals(node.getStr("nodeType"))) {
                continue;
            }
            JSONObject params = node.getJSONObject("params");
            String cls = params == null ? null : trimToNull(params.getStr("vehicleClass"));
            if (cls != null) {
                classes.add(cls.toUpperCase());
            }
        }
        return classes;
    }

    /** 子流程内联展开（不能解析或无子流程时原样返回）；展开失败仅告警，不影响能力粗估 */
    private JSONObject expand(JSONObject graph, SubChainResolver resolver) {
        if (graph == null || resolver == null) {
            return graph;
        }
        return PlanGraphCompiler.expandSubChains(graph, resolver, new ArrayList<>(), new ArrayList<>());
    }

    private JSONObject parse(String payload) {
        if (isBlank(payload)) {
            return null;
        }
        try {
            return JSONUtil.parseObj(payload);
        } catch (Exception e) {
            return null;
        }
    }

    private JSONArray nodesOf(String payload) {
        JSONObject graph = parse(payload);
        return graph == null ? null : graph.getJSONArray("nodes");
    }

    private OrchestrationGraphMapper requireMapper() {
        OrchestrationGraphMapper mapper = mapper();
        if (mapper == null) {
            throw new IllegalStateException("数据库不可用，策略图无法持久化");
        }
        return mapper;
    }

    private static String format(LocalDateTime time) {
        return time == null ? null : TIME_FORMATTER.format(time);
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
