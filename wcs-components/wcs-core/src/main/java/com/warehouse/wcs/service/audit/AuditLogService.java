package com.warehouse.wcs.service.audit;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.AuditLogEntity;
import com.warehouse.wcs.mapper.AuditLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

/**
 * 操作审计日志服务
 *
 * 写入失败只记 warn 不抛出（审计不应影响业务主流程）。
 */
@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    private final AuditLogMapper mapper;

    public AuditLogService(AuditLogMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * 保存一条审计日志（失败静默）
     */
    public void save(AuditLogEntity auditLog) {
        try {
            mapper.insert(auditLog);
        } catch (Exception e) {
            log.warn("保存审计日志失败: {}", e.getMessage());
        }
    }

    /**
     * 查询审计日志（审计查看页用）
     *
     * @param startTime 开始时间（含），null 不限
     * @param endTime   结束时间（含），null 不限
     * @param username  操作人精确匹配，null 不限
     * @param module    模块精确匹配，null 不限
     * @param success   是否成功：null=全部 1=成功 0=失败
     * @param keyword   路径/参数/结果关键字
     * @param limit     最大条数
     */
    public List<AuditLogEntity> query(LocalDateTime startTime, LocalDateTime endTime,
                                      String username, String module, Integer success,
                                      String keyword, int limit) {
        LambdaQueryWrapper<AuditLogEntity> wrapper = new LambdaQueryWrapper<>();

        if (startTime != null) {
            wrapper.ge(AuditLogEntity::getCreateTime, startTime);
        }
        if (endTime != null) {
            wrapper.le(AuditLogEntity::getCreateTime, endTime);
        }
        if (username != null && !username.isEmpty()) {
            wrapper.eq(AuditLogEntity::getUsername, username);
        }
        if (module != null && !module.isEmpty()) {
            wrapper.eq(AuditLogEntity::getModule, module);
        }
        if (success != null) {
            wrapper.eq(AuditLogEntity::getSuccess, success);
        }
        if (keyword != null && !keyword.isEmpty()) {
            wrapper.and(w -> w
                    .like(AuditLogEntity::getPath, keyword)
                    .or()
                    .like(AuditLogEntity::getParams, keyword)
                    .or()
                    .like(AuditLogEntity::getResult, keyword));
        }

        wrapper.orderByDesc(AuditLogEntity::getCreateTime);
        wrapper.last("LIMIT " + Math.max(1, Math.min(limit, 2000)));

        List<AuditLogEntity> list = mapper.selectList(wrapper);
        return list != null ? list : Collections.emptyList();
    }
}
