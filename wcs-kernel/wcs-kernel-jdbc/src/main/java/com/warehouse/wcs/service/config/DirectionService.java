package com.warehouse.wcs.service.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.constant.DirectionAisleSource;
import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.entity.DirectionEntity;
import com.warehouse.wcs.mapper.DirectionMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

/**
 * 任务方向字典服务 — t_direction 的唯一读写入口。
 */
@Service
public class DirectionService {
    @Autowired
    private DirectionRegistry directionRegistry;


    private static final Logger log = LoggerFactory.getLogger(DirectionService.class);
    private static final List<String> BUILT_IN = java.util.Arrays.asList(
            DirectionRegistry.INBOUND, DirectionRegistry.OUTBOUND,
            DirectionRegistry.REPLENISH, DirectionRegistry.MOVE);

    private final DirectionMapper mapper;

    public DirectionService(DirectionMapper mapper) {
        this.mapper = mapper;
    }

    public List<DirectionEntity> listAll() {
        return mapper.selectList(new LambdaQueryWrapper<DirectionEntity>()
                .orderByAsc(DirectionEntity::getResolveOrder)
                .orderByAsc(DirectionEntity::getId));
    }

    public List<DirectionEntity> listEnabled() {
        return mapper.selectAllEnabled();
    }

    /**
     * 刷新 DirectionRegistry 内存快照（启动或字典变更后调用）。
     *
     * <p>必须传「全量字典」而非「已启用子集」：{@link DirectionRegistry#loadFromDatabase}
     * 以「表内一条记录都没有」作为数据库未升级的判据并保留内置方向兜底。
     * 若传启用子集，用户把方向全部禁用时列表为空 → 被误判成「表未升级」→ 注册表拒绝清空，
     * 禁用操作被静默回滚（表现为最后禁用的那条方向仍然生效）。</p>
     */
    public void reloadRegistry() {
        directionRegistry.loadFromDatabase(listAll());
    }

    public DirectionEntity save(DirectionEntity entity) {
        if (entity == null || entity.getCode() == null || entity.getCode().trim().isEmpty()) {
            throw new IllegalArgumentException("方向编码不能为空");
        }
        String code = entity.getCode().trim().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9_]{2,32}")) {
            throw new IllegalArgumentException("方向编码必须为 2~32 位大写字母/数字/下划线");
        }
        if (entity.getDisplayName() == null || entity.getDisplayName().trim().isEmpty()) {
            throw new IllegalArgumentException("方向名称不能为空");
        }
        entity.setCode(code);
        entity.setDisplayName(entity.getDisplayName().trim());
        entity.setAisleSource(DirectionAisleSource.fromOrDefault(entity.getAisleSource()).name());
        if (entity.getResolveOrder() == null) entity.setResolveOrder(100);
        if (entity.getEnabled() == null) entity.setEnabled(true);
        if (entity.getApiCreatable() == null) entity.setApiCreatable(true);
        if (entity.getUserCreatable() == null) entity.setUserCreatable(false);
        if (entity.getAutoResolvable() == null) entity.setAutoResolvable(false);
        entity.setWmsResolvable(entity.getAutoResolvable());
        if (entity.getRequiresTargetCode() == null) entity.setRequiresTargetCode(false);
        if (entity.getSupportsAutoTarget() == null) entity.setSupportsAutoTarget(false);
        if (entity.getSupportsDirectAisle() == null) entity.setSupportsDirectAisle(false);
        if (entity.getDescription() == null) entity.setDescription("");

        DirectionEntity existing = mapper.selectOne(new LambdaQueryWrapper<DirectionEntity>()
                .eq(DirectionEntity::getCode, code));
        if (existing != null) {
            entity.setId(existing.getId());
            mapper.updateById(entity);
        } else {
            entity.setId(null);
            mapper.insert(entity);
        }
        reloadRegistry();
        log.info("[方向字典] 保存方向 {}", code);
        return entity;
    }

    public void delete(Long id) {
        DirectionEntity entity = mapper.selectById(id);
        if (entity == null) {
            throw new IllegalArgumentException("方向不存在: " + id);
        }
        if (BUILT_IN.contains(entity.getCode())) {
            throw new IllegalArgumentException("内置方向不允许删除，可改为禁用: " + entity.getCode());
        }
        mapper.deleteById(id);
        reloadRegistry();
        log.info("[方向字典] 删除方向 {}", entity.getCode());
    }

    public void toggle(Long id, boolean enabled) {
        DirectionEntity entity = mapper.selectById(id);
        if (entity == null) {
            throw new IllegalArgumentException("方向不存在: " + id);
        }
        entity.setEnabled(enabled);
        mapper.updateById(entity);
        reloadRegistry();
    }
}
