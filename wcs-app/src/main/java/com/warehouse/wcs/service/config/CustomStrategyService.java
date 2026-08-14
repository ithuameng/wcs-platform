package com.warehouse.wcs.service.config;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.CustomStrategyEntity;
import com.warehouse.wcs.mapper.CustomStrategyMapper;
import com.warehouse.wcs.model.CustomStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import com.warehouse.wcs.service.config.spi.CustomStrategyProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 自定义策略管理服务
 *
 * 负责自定义策略的 CRUD 和模型转换。
 */
@Service
public class CustomStrategyService implements CustomStrategyProvider {

    private static final Logger log = LoggerFactory.getLogger(CustomStrategyService.class);

    private final CustomStrategyMapper mapper;

    public CustomStrategyService(CustomStrategyMapper mapper) {
        this.mapper = mapper;
    }

    /** 获取所有已启用的自定义策略 */
    public List<CustomStrategy> listEnabled() {
        List<CustomStrategyEntity> entities = mapper.selectList(
                new LambdaQueryWrapper<CustomStrategyEntity>()
                        .eq(CustomStrategyEntity::getEnabled, true));
        return entities.stream().map(this::toModel).collect(Collectors.toList());
    }

    /** 获取所有自定义策略（含禁用） */
    public List<CustomStrategyEntity> listAll() {
        return mapper.selectList(null);
    }

    /** 按名称获取 */
    public CustomStrategy getByName(String strategyName) {
        CustomStrategyEntity entity = mapper.selectOne(
                new LambdaQueryWrapper<CustomStrategyEntity>()
                        .eq(CustomStrategyEntity::getStrategyName, strategyName));
        return entity != null ? toModel(entity) : null;
    }

    /** 按ID获取 */
    public CustomStrategyEntity getById(Long id) {
        return mapper.selectById(id);
    }

    /** 保存或更新 */
    public CustomStrategyEntity saveOrUpdate(CustomStrategyEntity entity) {
        if (entity.getId() != null) {
            mapper.updateById(entity);
        } else {
            mapper.insert(entity);
        }
        log.info("自定义策略已保存: {}", entity.getStrategyName());
        return entity;
    }

    /** 删除 */
    public boolean delete(Long id) {
        int rows = mapper.deleteById(id);
        if (rows > 0) {
            log.info("自定义策略已删除: id={}", id);
            return true;
        }
        return false;
    }

    /** Entity → Model */
    public CustomStrategy toModel(CustomStrategyEntity entity) {
        List<CustomStrategy.StepDef> steps = new ArrayList<>();
        if (entity.getStepDefinitions() != null && !entity.getStepDefinitions().isEmpty()) {
            try {
                JSONArray arr = JSONUtil.parseArray(entity.getStepDefinitions());
                for (int i = 0; i < arr.size(); i++) {
                    JSONObject obj = arr.getJSONObject(i);

                    // 解析降级查找链
                    List<CustomStrategy.FallbackSource> fallbackSources = new ArrayList<>();
                    JSONArray fbArr = obj.getJSONArray("fallbackSources");
                    if (fbArr != null && !fbArr.isEmpty()) {
                        for (int j = 0; j < fbArr.size(); j++) {
                            JSONObject fbObj = fbArr.getJSONObject(j);
                            fallbackSources.add(CustomStrategy.FallbackSource.builder()
                                    .zone(fbObj.getStr("zone"))
                                    .expectState(fbObj.getStr("expectState"))
                                    .scope(fbObj.getStr("scope", "CODE_ASC"))
                                    .excludeCodes(fbObj.getStr("excludeCodes", ""))
                                    .designatedCodes(fbObj.getStr("designatedCodes", ""))
                                    .build());
                        }
                    }

                    steps.add(CustomStrategy.StepDef.builder()
                            .stepNo(obj.getInt("stepNo", i + 1))
                            .stepType(obj.getStr("stepType", "CARRY"))
                            .fromZone(obj.getStr("fromZone"))
                            .fromExpect(obj.getStr("fromExpect"))
                            .fromAfter(obj.getStr("fromAfter"))
                            .toZone(obj.getStr("toZone"))
                            .toExpect(obj.getStr("toExpect"))
                            .toAfter(obj.getStr("toAfter"))
                            .label(obj.getStr("label", ""))
                            .usePrevToAsFrom(obj.getBool("usePrevToAsFrom", false))
                            .useStepToAsFrom(obj.getInt("useStepToAsFrom", 0))
                            .dynamicSourceAfter(obj.getBool("dynamicSourceAfter", false))
                            .excludeCodes(obj.getStr("excludeCodes", ""))
                            .designatedCodes(obj.getStr("designatedCodes", ""))
                            .primaryScope(obj.getStr("primaryScope", ""))
                            .fallbackSources(fallbackSources.isEmpty() ? null : fallbackSources)
                            .build());
                }
            } catch (Exception e) {
                log.error("解析自定义策略步骤定义失败: {}", entity.getStrategyName(), e);
            }
        }

        return CustomStrategy.builder()
                .strategyName(entity.getStrategyName())
                .displayName(entity.getDisplayName())
                .description(entity.getDescription())
                .taskType(entity.getTaskType())
                .enabled(entity.getEnabled() != null && entity.getEnabled())
                .steps(steps)
                .build();
    }
}
