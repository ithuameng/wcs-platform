package com.warehouse.wcs.config;

import cn.hutool.json.JSONNull;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

/**
 * 全局 Jackson 校正：Hutool JSONObject 用 {@link JSONNull} 表示 null，
 * Jackson 默认找不到它的序列化器，会在响应写出阶段抛 500（如策略图保存接口）。
 * 这里统一把 JSONNull 写成 JSON null，而不是逐接口拆 JSONObject 为 Map。
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer hutoolJsonNullCustomizer() {
        return builder -> builder.serializerByType(JSONNull.class, new JsonSerializer<JSONNull>() {
            @Override
            public void serialize(JSONNull value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
                gen.writeNull();
            }
        });
    }
}
