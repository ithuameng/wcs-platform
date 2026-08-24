package com.warehouse.wcs.sdk.example;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.sdk.WcsClient;
import com.warehouse.wcs.sdk.WcsConfig;
import com.warehouse.wcs.sdk.dto.request.*;
import com.warehouse.wcs.sdk.dto.response.*;

/**
 * WCS Client 使用示例（Jackson 实现）
 *
 * <p>WMS 可参考此示例快速接入。</p>
 */
public class WcsClientJacksonExample {

    public static void main(String[] args) {
        // 1. 配置 WCS 地址
        WcsConfig config = new WcsConfig("192.168.1.84", 12000);

        // 2. 创建 Jackson JSON 转换器
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

        WcsClient.JsonConverter converter = new WcsClient.JsonConverter() {
            @Override
            public String toJson(Object obj) {
                try {
                    return mapper.writeValueAsString(obj);
                } catch (Exception e) {
                    throw new RuntimeException("JSON 序列化失败", e);
                }
            }

            @Override
            public <T> T fromJson(String json, Class<T> clazz) {
                try {
                    return mapper.readValue(json, clazz);
                } catch (Exception e) {
                    throw new RuntimeException("JSON 反序列化失败", e);
                }
            }
        };

        // 3. 创建客户端
        WcsClient client = new WcsClient(config, converter);

        // ==================== 示例 ====================

        try {
            // ---- 空架绑定 ----
            System.out.println("=== 空架绑定 ===");
            PositionResponse posResp = client.bindRack(new BindRackRequest("BUFFER_01"));
            System.out.println("成功: " + posResp.isSuccess() + ", 状态: " + posResp.getCurrentState());

            // ---- 托盘绑定 ----
            System.out.println("=== 托盘绑定 ===");
            posResp = client.bindPallet(new BindPalletRequest("BUFFER_01", "PALLET_001"));
            System.out.println("成功: " + posResp.isSuccess() + ", 状态: " + posResp.getCurrentState());

            // ---- 入库任务 ----
            System.out.println("=== 入库任务 ===");
            TaskResponse taskResp = client.submitInbound(
                    new InboundTaskRequest("WMS-IN-001", "BUFFER_01", "STORE_01", 500));
            System.out.println("成功: " + taskResp.isSuccess() + ", 步骤: " + taskResp.getTotalSteps());

            // ---- 出库任务（不指定目标） ----
            System.out.println("=== 出库任务（自动分配） ===");
            taskResp = client.submitOutbound(new OutboundTaskRequest("WMS-OUT-001", "STORE_01"));
            System.out.println("成功: " + taskResp.isSuccess() + ", 目标: " + taskResp.getToCode());

            // ---- 出库任务（指定目标） ----
            System.out.println("=== 出库任务（指定目标） ===");
            taskResp = client.submitOutbound(new OutboundTaskRequest("WMS-OUT-002", "STORE_02", "BUFFER_06"));
            System.out.println("成功: " + taskResp.isSuccess() + ", 目标: " + taskResp.getToCode());

            // ---- 移库任务 ----
            System.out.println("=== 移库任务 ===");
            taskResp = client.submitMove(new MoveTaskRequest("WMS-MOVE-001", "STORE_01", "STORE_05"));
            System.out.println("成功: " + taskResp.isSuccess());

            // ---- 取消任务 ----
            System.out.println("=== 取消任务 ===");
            taskResp = client.cancelTask(new CancelTaskRequest("WMS-OUT-001"));
            System.out.println("成功: " + taskResp.isSuccess() + ", 消息: " + taskResp.getMessage());

        } catch (Exception e) {
            System.err.println("调用失败: " + e.getMessage());
            e.printStackTrace();
        }
    }
}