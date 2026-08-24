package com.warehouse.wcs.sdk;

import com.warehouse.wcs.sdk.dto.request.*;
import com.warehouse.wcs.sdk.dto.response.*;
import com.warehouse.wcs.sdk.exception.WcsException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * WCS 客户端 — 供 WMS 系统调用 WCS 接口的工具类
 *
 * <p>使用方式：</p>
 * <pre>
 * WcsConfig config = new WcsConfig("192.168.1.84", 12000);
 * WcsClient client = new WcsClient(config);
 *
 * // 入库
 * TaskResponse resp = client.submitInbound(new InboundTaskRequest("TASK001", "BUF01", "STORE01"));
 * </pre>
 *
 * <p>依赖：Java 11+（使用 java.net.http.HttpClient）</p>
 * <p>JSON 处理：需自行提供 JSON 工具（如 Jackson、Gson、Fastjson），
 * 或实现 {@link JsonConverter} 接口。</p>
 */
public class WcsClient {

    private final WcsConfig config;
    private final HttpClient httpClient;
    private JsonConverter jsonConverter;

    // ==================== API 路径 ====================
    private static final String PATH_BIND_RACK      = "/api/wms/positions/bind-rack";
    private static final String PATH_BIND_PALLET    = "/api/wms/positions/bind-pallet";
    private static final String PATH_UNBIND_RACK    = "/api/wms/positions/unbind-rack";
    private static final String PATH_UNBIND_PALLET  = "/api/wms/positions/unbind-pallet";
    private static final String PATH_INBOUND        = "/api/wms/tasks/inbound";
    private static final String PATH_OUTBOUND       = "/api/wms/tasks/outbound";
    private static final String PATH_MOVE           = "/api/wms/tasks/move";
    private static final String PATH_CANCEL         = "/api/wms/tasks/cancel";

    // ==================== 构造 ====================

    public WcsClient(WcsConfig config) {
        this.config = config;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(config.getConnectTimeout()))
                .build();
    }

    public WcsClient(WcsConfig config, JsonConverter jsonConverter) {
        this(config);
        this.jsonConverter = jsonConverter;
    }

    // ==================== JSON 转换器接口 ====================

    /**
     * JSON 转换器接口。
     * WMS 可根据自身使用的 JSON 库实现此接口（Jackson / Gson / Fastjson 等）。
     */
    public interface JsonConverter {
        String toJson(Object obj);
        <T> T fromJson(String json, Class<T> clazz);
    }

    public void setJsonConverter(JsonConverter converter) {
        this.jsonConverter = converter;
    }

    // ==================== 库位操作 ====================

    /**
     * 空架绑定仓位：FREE → HAS_RACK
     */
    public PositionResponse bindRack(BindRackRequest request) {
        return executePost(PATH_BIND_RACK, request, PositionResponse.class);
    }

    /**
     * 托盘绑定仓位：HAS_RACK → HAS_RACK_GOODS（无空架模式：FREE → HAS_RACK_GOODS）
     */
    public PositionResponse bindPallet(BindPalletRequest request) {
        return executePost(PATH_BIND_PALLET, request, PositionResponse.class);
    }

    /**
     * 空架解绑仓位：HAS_RACK → FREE
     */
    public PositionResponse unbindRack(UnbindRackRequest request) {
        return executePost(PATH_UNBIND_RACK, request, PositionResponse.class);
    }

    /**
     * 托盘解绑仓位：HAS_RACK_GOODS → HAS_RACK（无空架模式：HAS_RACK_GOODS → FREE）
     */
    public PositionResponse unbindPallet(UnbindPalletRequest request) {
        return executePost(PATH_UNBIND_PALLET, request, PositionResponse.class);
    }

    // ==================== 任务操作 ====================

    /**
     * 下发入库任务
     */
    public TaskResponse submitInbound(InboundTaskRequest request) {
        return executePost(PATH_INBOUND, request, TaskResponse.class);
    }

    /**
     * 下发出库任务（toCode 可选，不传则 WCS 自动分配）
     */
    public TaskResponse submitOutbound(OutboundTaskRequest request) {
        return executePost(PATH_OUTBOUND, request, TaskResponse.class);
    }

    /**
     * 下发移库任务
     */
    public TaskResponse submitMove(MoveTaskRequest request) {
        return executePost(PATH_MOVE, request, TaskResponse.class);
    }

    /**
     * 取消任务
     */
    public TaskResponse cancelTask(CancelTaskRequest request) {
        return executePost(PATH_CANCEL, request, TaskResponse.class);
    }

    // ==================== 内部方法 ====================

    /**
     * 执行 POST 请求
     */
    private <T> T executePost(String path, Object request, Class<T> responseClass) {
        String url = config.getBaseUrl() + path;
        String jsonBody = serialize(request);

        try {
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofMillis(config.getReadTimeout()))
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

            HttpResponse<String> httpResponse = httpClient.send(httpRequest,
                    HttpResponse.BodyHandlers.ofString());

            int statusCode = httpResponse.statusCode();
            String responseBody = httpResponse.body();

            if (statusCode != 200) {
                throw new WcsException(statusCode, responseBody);
            }

            return deserialize(responseBody, responseClass);

        } catch (IOException e) {
            throw new WcsException("WCS 请求失败: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WcsException("WCS 请求被中断: " + e.getMessage(), e);
        }
    }

    /**
     * 序列化请求对象为 JSON
     */
    private String serialize(Object obj) {
        if (jsonConverter != null) {
            return jsonConverter.toJson(obj);
        }
        // 兜底：使用简单的字符串拼接（仅支持基本类型和字符串）
        return simpleToJson(obj);
    }

    /**
     * 反序列化 JSON 为响应对象
     */
    private <T> T deserialize(String json, Class<T> clazz) {
        if (jsonConverter != null) {
            return jsonConverter.fromJson(json, clazz);
        }
        throw new WcsException("未配置 JsonConverter，无法解析响应: " + json);
    }

    /**
     * 简单的对象转 JSON（仅作兜底，建议使用 Jackson/Gson）
     */
    private String simpleToJson(Object obj) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        try {
            for (java.lang.reflect.Field field : obj.getClass().getDeclaredFields()) {
                field.setAccessible(true);
                Object value = field.get(obj);
                if (value == null) continue;
                if (!first) sb.append(",");
                sb.append("\"").append(field.getName()).append("\":");
                if (value instanceof Number || value instanceof Boolean) {
                    sb.append(value);
                } else {
                    sb.append("\"").append(value.toString()
                            .replace("\\", "\\\\")
                            .replace("\"", "\\\"")).append("\"");
                }
                first = false;
            }
        } catch (Exception e) {
            throw new WcsException("JSON 序列化失败: " + e.getMessage());
        }
        sb.append("}");
        return sb.toString();
    }
}