package com.warehouse.wcs.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 全局插件配置。
 *
 * <p>必须注册 {@link PaginationInnerInterceptor}，否则 {@code BaseMapper.selectPage}
 * 不会生成 LIMIT/OFFSET，会退化为全表查询（告警历史页 size=15 却返回全部记录即此原因）。
 * 该拦截器对所有模块的 Mapper 生效，包括 wcs-plc-starter 的告警与规则触发历史。</p>
 */
@Configuration
public class MybatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}
