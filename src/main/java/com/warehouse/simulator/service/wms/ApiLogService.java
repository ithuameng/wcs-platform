package com.warehouse.simulator.service.wms;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.simulator.entity.ApiLogEntity;
import com.warehouse.simulator.mapper.ApiLogMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

/**
 * 接口调用日志服务（WMS + RCS）
 */
@Service
public class ApiLogService {

    private final ApiLogMapper mapper;

    public ApiLogService(ApiLogMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * 保存一条日志
     */
    public void save(ApiLogEntity log) {
        mapper.insert(log);
    }

    /**
     * 查询日志
     *
     * @param startTime 开始时间（含），null 不限
     * @param endTime   结束时间（含），null 不限
     * @param success   是否成功：null=全部 1=成功 0=失败
     * @param keyword   API路径或描述关键字
     * @param limit     最大条数
     */
    public List<ApiLogEntity> query(LocalDateTime startTime, LocalDateTime endTime,
                                        Integer success, String keyword, int limit) {
        return query(startTime, endTime, success, keyword, null, limit);
    }

    /**
     * 查询日志（带接口描述过滤）
     *
     * @param apiDesc   接口描述精确匹配，null 不限
     */
    public List<ApiLogEntity> query(LocalDateTime startTime, LocalDateTime endTime,
                                        Integer success, String keyword, String apiDesc, int limit) {
        LambdaQueryWrapper<ApiLogEntity> wrapper = new LambdaQueryWrapper<>();

        if (startTime != null) {
            wrapper.ge(ApiLogEntity::getCreateTime, startTime);
        }
        if (endTime != null) {
            wrapper.le(ApiLogEntity::getCreateTime, endTime);
        }
        if (success != null) {
            wrapper.eq(ApiLogEntity::getSuccess, success);
        }
        if (apiDesc != null && !apiDesc.isEmpty()) {
            wrapper.eq(ApiLogEntity::getApiDesc, apiDesc);
        }
        if (keyword != null && !keyword.isEmpty()) {
            wrapper.and(w -> w
                    .like(ApiLogEntity::getApiPath, keyword)
                    .or()
                    .like(ApiLogEntity::getApiDesc, keyword)
                    .or()
                    .like(ApiLogEntity::getRequestBody, keyword));
        }

        wrapper.orderByDesc(ApiLogEntity::getCreateTime);
        wrapper.last("LIMIT " + Math.max(1, Math.min(limit, 2000)));

        List<ApiLogEntity> list = mapper.selectList(wrapper);
        return list != null ? list : Collections.<ApiLogEntity>emptyList();
    }
}
