package com.warehouse.wcs.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.warehouse.wcs.entity.AuditLogEntity;
import com.warehouse.wcs.mapper.AuditLogMapper;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * 操作审计日志服务
 */
@Service
public class AuditLogService {

    private final AuditLogMapper auditLogMapper;

    public AuditLogService(AuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    /**
     * 保存审计日志
     */
    public void save(AuditLogEntity entity) {
        auditLogMapper.insert(entity);
    }

    /**
     * 分页查询审计日志
     */
    public Map<String, Object> pageQuery(int page, int size, String operator,
                                          String operateType, String targetType,
                                          String startTime, String endTime) {
        LambdaQueryWrapper<AuditLogEntity> wrapper = new LambdaQueryWrapper<>();
        if (operator != null && !operator.isEmpty()) {
            wrapper.eq(AuditLogEntity::getOperator, operator);
        }
        if (operateType != null && !operateType.isEmpty()) {
            wrapper.eq(AuditLogEntity::getOperateType, operateType);
        }
        if (targetType != null && !targetType.isEmpty()) {
            wrapper.eq(AuditLogEntity::getTargetType, targetType);
        }
        if (startTime != null && !startTime.isEmpty()) {
            wrapper.ge(AuditLogEntity::getCreateTime, startTime + " 00:00:00");
        }
        if (endTime != null && !endTime.isEmpty()) {
            wrapper.le(AuditLogEntity::getCreateTime, endTime + " 23:59:59");
        }
        wrapper.orderByDesc(AuditLogEntity::getCreateTime);

        Page<AuditLogEntity> resultPage = auditLogMapper.selectPage(new Page<>(page, size), wrapper);

        Map<String, Object> result = new HashMap<>();
        result.put("records", resultPage.getRecords());
        result.put("total", resultPage.getTotal());
        result.put("page", resultPage.getCurrent());
        result.put("size", resultPage.getSize());
        return result;
    }
}
