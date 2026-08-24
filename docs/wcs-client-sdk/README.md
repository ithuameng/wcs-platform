# WCS Client SDK

WCS 仓库控制系统的 Java 客户端 SDK，供上游 WMS 系统快速接入。

## 快速开始

### 1. 复制源码

将 `src/` 目录下的所有文件复制到 WMS 项目的对应包路径中。

### 2. 引入 JSON 依赖

SDK 需要 JSON 序列化/反序列化能力，请根据 WMS 项目使用的技术栈选择：

**Maven（Jackson）：**
```xml
<dependency>
    <groupId>com.fasterxml.jackson.core</groupId>
    <artifactId>jackson-databind</artifactId>
    <version>2.15.0</version>
</dependency>
```

**Maven（Fastjson）：**
```xml
<dependency>
    <groupId>com.alibaba</groupId>
    <artifactId>fastjson</artifactId>
    <version>2.0.50</version>
</dependency>
```

**Gradle（Jackson）：**
```groovy
implementation 'com.fasterxml.jackson.core:jackson-databind:2.15.0'
```

### 3. 实现 JsonConverter 接口

```java
// Jackson 实现
WcsClient client = new WcsClient(config, new WcsClient.JsonConverter() {
    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public String toJson(Object obj) {
        try { return mapper.writeValueAsString(obj); }
        catch (Exception e) { throw new RuntimeException(e); }
    }

    @Override
    public <T> T fromJson(String json, Class<T> clazz) {
        try { return mapper.readValue(json, clazz); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
});
```

### 4. 调用 API

```java
// 创建客户端
WcsConfig config = new WcsConfig("192.168.1.84", 12000);
WcsClient client = new WcsClient(config, jacksonConverter);

// 空架绑定
PositionResponse r1 = client.bindRack(new BindRackRequest("BUFFER_01"));

// 托盘绑定
PositionResponse r2 = client.bindPallet(new BindPalletRequest("BUFFER_01", "PALLET_001"));

// 入库
TaskResponse r3 = client.submitInbound(new InboundTaskRequest("IN-001", "BUFFER_01", "STORE_01", 500));

// 出库（不指定目标，WCS 自动分配）
TaskResponse r4 = client.submitOutbound(new OutboundTaskRequest("OUT-001", "STORE_01"));

// 出库（指定目标）
TaskResponse r5 = client.submitOutbound(new OutboundTaskRequest("OUT-002", "STORE_01", "BUFFER_06"));

// 取消
TaskResponse r6 = client.cancelTask(new CancelTaskRequest("IN-001"));
```

## API 一览

### 库位操作

| 方法 | 对应接口 | 描述 |
|------|---------|------|
| `bindRack(BindRackRequest)` | `POST /api/wms/positions/bind-rack` | 空架绑定 FREE → HAS_RACK |
| `bindPallet(BindPalletRequest)` | `POST /api/wms/positions/bind-pallet` | 托盘绑定 HAS_RACK → HAS_RACK_GOODS |
| `unbindRack(UnbindRackRequest)` | `POST /api/wms/positions/unbind-rack` | 空架解绑 HAS_RACK → FREE |
| `unbindPallet(UnbindPalletRequest)` | `POST /api/wms/positions/unbind-pallet` | 托盘解绑 HAS_RACK_GOODS → HAS_RACK |

### 任务操作

| 方法 | 对应接口 | 描述 |
|------|---------|------|
| `submitInbound(InboundTaskRequest)` | `POST /api/wms/tasks/inbound` | 入库任务（需指定源和目标） |
| `submitOutbound(OutboundTaskRequest)` | `POST /api/wms/tasks/outbound` | 出库任务（toCode 可选） |
| `submitMove(MoveTaskRequest)` | `POST /api/wms/tasks/move` | 移库任务 |
| `cancelTask(CancelTaskRequest)` | `POST /api/wms/tasks/cancel` | 取消任务 |

## 响应说明

所有接口返回的响应对象继承自 `WcsResponse`：

| 字段 | 类型 | 说明 |
|------|------|------|
| `success` | boolean | 是否成功 |
| `message` | String | 提示信息 |

### TaskResponse 额外字段

| 字段 | 类型 | 说明 |
|------|------|------|
| `taskNo` | String | 任务单号 |
| `taskType` | String | 任务类型 |
| `totalSteps` | Integer | AGV 步骤总数 |
| `toCode` | String | 目标位置（出库自动分配时返回） |
| `reason` | String | 取消原因 |

### PositionResponse 额外字段

| 字段 | 类型 | 说明 |
|------|------|------|
| `positionCode` | String | 仓位编码 |
| `currentState` | String | 操作后的状态 |
| `palletCode` | String | 托盘条码 |

## 异常处理

所有请求失败时抛出 `WcsException`：

```java
try {
    TaskResponse resp = client.submitInbound(request);
    if (resp.isSuccess()) {
        System.out.println("任务已下发: " + resp.getTaskNo());
    }
} catch (WcsException e) {
    System.err.println("调用失败: " + e.getMessage());
}
```

## 依赖

- **Java 11+**（使用 `java.net.http.HttpClient`）
- **JSON 库**（需自行提供 Jackson / Gson / Fastjson 等实现）