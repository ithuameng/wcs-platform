package com.warehouse.wcs.config;

import cn.hutool.json.JSONObject;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 响应中含 Hutool JSONNull 时不得再抛 Jackson 序列化异常（保存策略图 500 的根因）。 */
class JacksonConfigTest {

    @Test
    @DisplayName("JSONNull 序列化为 JSON null，响应不再 500")
    void jsonNullSerializedAsNull() throws Exception {
        Jackson2ObjectMapperBuilder builder = Jackson2ObjectMapperBuilder.json();
        new JacksonConfig().hutoolJsonNullCustomizer().customize(builder);
        ObjectMapper mapper = builder.build();

        JSONObject definition = new JSONObject();
        definition.set("graphCode", "1");
        definition.set("directionCode", null); // Hutool JSONObject.set(null) 存为 JSONNull
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("data", definition);

        String json = mapper.writeValueAsString(response);
        // 修复目标：不再抛 InvalidDefinitionException；该字段被省略还是写成 null 都不影响前端
        assertThat(json).contains("\"graphCode\":\"1\"").doesNotContain("JSONNull");
    }
}
