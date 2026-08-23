# WES → WCS 接入改造任务书（供 AI 执行）

| 项目 | 内容 |
|---|---|
| 目标项目 | `D:/projects/wes-4.82`（RuoYi-Vue-Plus 体系，Java 17，MyBatis-Plus） |
| 配套设计文档 | `D:/projects/wcs-platform/docs/wes-wcs-integration-design.md`（本文档为代码级执行版，冲突时以本文档为准） |
| 版本 | v1.0 |
| 日期 | 2026-08-23 |

---

## 0. 给执行 AI 的使用说明

1. 本任务书是**代码级改造规格**，列出所有要新增/修改的文件、方法、逻辑与验收标准；
2. 任务书中引用的是 **RCS 现有实现作为参照物**，所有 WCS 新逻辑应**仿照现有 RCS 实现的结构与风格**编写；
3. 涉及 `genCreateRcsTask` 的调用点改造时，**保持方法签名一致**（`genCreateWcsTask(LogisticsInsTask, BasLocation, BasLocation)`），四个分配服务只做「方法名替换 + import 替换」，避免大范围重构；
4. **不得改动**：`t_conn_api` 表结构、`IcommonService.handleInsTaskResultBack`、XXL-Job 调度框架、库位/指令数据模型；
5. 所有 WCS 报文一律 `Content-Type: application/json`，发送复用 `HttpClientUtils.sendPost(ip, port, url, requestData, timeOut)`；
6. RCS 通道改造期间保留（`rcs.enabled` 保持配置值），**验收通过后**再置 `rcs.enabled=false`。

---

## 1. 改造目标

将 WES 的 AGV 搬运任务通道从 RCS 直连切换为 WCS：

- 8 类作业指令（`IN/OUT/TRF/CNT/BACK/OUT_BACK/CALL/CNT_BACK`）下发到 WCS 三个任务接口（`inbound/outbound/move`）；
- 接收 WCS 任务状态回调（`CREATED/EXECUTING/DONE/FAILED/CANCELLED`）回写 WES 指令状态机；
- 库位绑定/解绑状态同步到 WCS 四个 positions 接口；
- 任务取消改调 WCS `cancel` 接口。

---

## 2. WCS 接口协议速查（WES 只读侧）

### 2.1 任务下发接口（WES → WCS）

| 接口 | URL | 请求体 | 说明 |
|---|---|---|---|
| 入库 | `POST /api/wms/tasks/inbound` | `{"taskNo","fromCode","toCode","maxHeight"?}` | `maxHeight` 可选（整数，不传则不限制堆高） |
| 出库 | `POST /api/wms/tasks/outbound` | `{"taskNo","fromCode"}` | 目标缓存位由 WCS 自动分配，响应回 `toCode` |
| 移库 | `POST /api/wms/tasks/move` | `{"taskNo","fromCode","toCode","maxHeight"?}` | `maxHeight` 可选 |
| 取消 | `POST /api/wms/tasks/cancel` | `{"taskNo"}` | 不可取消时响应 `reason:"NOT_CANCELABLE"` |

### 2.2 库位同步接口（WES → WCS）

| 接口 | URL | 请求体 |
|---|---|---|
| 空架绑定仓位 | `POST /api/wms/positions/bind-rack` | `{"positionCode"}` |
| 托盘绑定空架 | `POST /api/wms/positions/bind-pallet` | `{"positionCode","palletCode"}` |
| 空架解绑仓位 | `POST /api/wms/positions/unbind-rack` | `{"positionCode"}` |
| 托盘解绑空架 | `POST /api/wms/positions/unbind-pallet` | `{"positionCode","palletCode"}` |

### 2.3 统一响应结构（WCS 返回）

```json
{ "success": true|false, "message": "…", "taskNo": "…", "taskType": "INBOUND|OUTBOUND|MOVE",
  "totalSteps": 3, "toCode": "…", "poolSize": 0, "reason": "…" }
```

**WES 必须识别的特殊响应场景：**

| 场景 | 响应特征 | WES 处理 |
|---|---|---|
| 任务入蓄单池 | `success:true`，`message` 含「已入蓄单池」，含 `poolSize` | 指令保持「1 已接收」，等 WCS 回调推进 |
| 出库缓存区已满 | `success:false`，`reason:"OUTBOUND_BUFFER_FULL"` | 指令置「6 异常」，提示重试 |
| 任务号重复 | `success:false`，`message` 含「任务号重复」 | 指令置「6 异常」，人工排查 |
| 源/目标库位非法 | `success:false`，`message` 含校验原因 | 指令置「6 异常」 |

### 2.4 回调报文（WCS → WES）

```json
{ "taskNo": "INS260823000001", "status": "DONE", "taskType": "INBOUND", "fromCode": "DOCK_01", "toCode": "A-01-01-01" }
```

`status` 取值：`CREATED / EXECUTING / DONE / FAILED / CANCELLED`。

---

## 3. WES 现有 RCS 接入链路（改造参照）

```
分配服务(Inbound/Outbound/Transfer/Count)
  └─ genCreateRcsTask(task, sourceLocation, targetLocation)   // ConnApiServiceImpl:216
       ├─ 构造 RcsTaskDto{batchNumber=instrNum, type=TRANSPORT, sourceCode, targetCode}
       └─ genConnApiInsert(WES, RCS, json, null, RCS_MOVE_TASK, desc, null, taskId, CREATE, null) → 落 t_conn_api
XXL-Job sendRcsTaskByConnApiHandler                            // ConnApiJobService:44
  └─ 轮询 from=WES,dest=RCS,async_status=CREATE
       └─ sendRcsTaskByConnApiHandler(connApi, task)            // ConnApiServiceImpl:285
            ├─ HttpClientUtils.sendPost(rcs.ip, rcs.port, rcsAddOrderUrl, requestData, timeOut)
            ├─ 成功(RcsTaskReturnDto.checkResultSuccessValid) → task.instrStatus=1
            └─ 失败 → connApi.resultFlag=ERROR, task.notes=msg
RCS 回调 POST /conn/connApi/rcsTaskResultBack                    // ConnApiController
  └─ doRcsTaskResultBack(dto, task)                             // ConnApiServiceImpl:232
       ├─ 按 batchNumber=instr_num 查指令
       ├─ 状态映射 2→2/3→3/4→4+wms=read+handleInsTaskResultBack/5→5+.../6→6
       └─ 前置校验 1→2→3→终态
库位同步 updateRcsShelfBoxStatusUrl(binCode, useStatus)         // BasLocationServiceImpl:371
取消 doCancel                                                   // LogisticsInsTaskServiceImpl:212
```

**涉及文件（绝对路径）：**

| 文件 | 关键内容 |
|---|---|
| `wes-4.82/wes-modules/wes-modules-conn/.../conn/impl/ConnApiServiceImpl.java` | 下发构造/发送/回传处理（改造核心） |
| `wes-4.82/wes-modules/wes-modules-conn/.../conn/controller/ConnApiController.java` | `rcsTaskResultBack` 回调端点 |
| `wes-4.82/wes-modules/wes-modules-job/.../job/service/ConnApiJobService.java` | `@XxlJob("sendRcsTaskByConnApiHandler")` |
| `wes-4.82/wes-modules/wes-modules-integrate/.../integrate/conifg/RcsApiConfig.java` | `@ConfigurationProperties(prefix="rcs")` |
| `wes-4.82/wes-modules/wes-modules-integrate/.../integrate/enums/ApiConnEnum.java` | 接口编码枚举 |
| `wes-4.82/wes-modules/wes-modules-integrate/.../integrate/domain/conn/dto/RcsTaskDto.java` | 下发 DTO |
| `wes-4.82/wes-modules/wes-modules-integrate/.../integrate/domain/conn/dto/RcsResultDto.java` | 回调 DTO |
| `wes-4.82/wes-modules/wes-modules-integrate/.../integrate/domain/conn/dto/RcsTaskReturnDto.java` | 响应 DTO |
| `wes-4.82/wes-modules/wes-modules-inbound/.../inbound/impl/InboundAllocationServiceImpl.java` | 入库 777、叫箱 381 两处调用 |
| `wes-4.82/wes-modules/wes-modules-outbound/.../outbound/impl/OutboundAllocationServiceImpl.java` | 出库 1088、回库 552 两处调用 |
| `wes-4.82/wes-modules/wes-modules-transfer/.../transfer/impl/TransferAllocationServiceImpl.java` | 移库 443 一处调用 |
| `wes-4.82/wes-modules/wes-modules-count/.../count/impl/CountAllocationServiceImpl.java` | 盘点回库 750、盘点 952 两处调用 |
| `wes-4.82/wes-modules/wes-modules-bas/.../bas/impl/BasLocationServiceImpl.java` | 库位同步 371 |
| `wes-4.82/wes-modules/wes-modules-logistics/.../logistics/impl/LogisticsInsTaskServiceImpl.java` | 取消 212 |
| `wes-4.82/wes-server/src/main/resources/application-dev.yml` | `rcs:` 配置段（235-246 行） |
| `wes-4.82/wes-common/wes-common-core/.../utils/HttpClientUtils.java` | `sendPost(ip, port, url, data, timeout)` |

---

## 4. 任务类型映射（核心，勿改错）

WCS 的 `move` 任务默认**仅支持 `STORAGE → STORAGE`**（存储区之间），回库类不能走 move，必须走 `inbound`（WCS 内置「余料回库」流向）。完整映射：

| WES `instr_type` | 业务场景 | WCS 接口 / `apiCode` | 请求体（fromCode/toCode 取 `reflectionCode01`，为空取 `locationCode`） |
|---|---|---|---|
| `IN` 入库 | 上架 | `inbound` / `WCS_INBOUND_TASK` | `{taskNo, fromCode=源, toCode=目标, maxHeight?}`（maxHeight 可选，配置 default-height 才下发） |
| `OUT` 出库 | 下架 | `outbound` / `WCS_OUTBOUND_TASK` | `{taskNo, fromCode=源}`（**目标忽略**，WCS 自动分配） |
| `TRF` 移库 | 库位移库 | `move` / `WCS_MOVE_TASK` | `{taskNo, fromCode=源, toCode=目标}` |
| `CNT` 盘点下架 | 库位→出库缓存区 | `outbound` / `WCS_OUTBOUND_TASK` | `{taskNo, fromCode=源}`（**目标忽略**） |
| `CNT_BACK` 盘点回库 | 缓存区→库位 | `inbound` / `WCS_INBOUND_TASK` | `{taskNo, fromCode=源, toCode=目标, maxHeight=配置值}` |
| `BACK` 回库 | 缓存区→库位 | `inbound` / `WCS_INBOUND_TASK` | 同上 |
| `OUT_BACK` 出库回库 | 缓存区→库位 | `inbound` / `WCS_INBOUND_TASK` | 同上 |
| `CALL` 叫箱 | 库位→出库缓存区 | `outbound` / `WCS_OUTBOUND_TASK` | `{taskNo, fromCode=源}`（**目标忽略**） |

**规则：**
- `OUT/CNT/CALL` 三个类型下发的报文**不携带 toCode**，即使调用处传入了 `targetLocation` 也忽略；
- `maxHeight`：WES 数据模型无堆高字段，**inbound 报文非必填**（WCS 已支持缺省，不传则不限制堆高）；如需携带，取配置 `wcs.default-height`（未配置则不传）；
- 任务号 `taskNo = instr_num`（指令号），为 WCS 幂等键，不得重复生成。

---

## 5. 改造文件总览

### 5.1 新增文件（5 个，均在 `wes-modules-integrate` 模块）

| # | 文件 | 说明 |
|---|---|---|
| 1 | `integrate/conifg/WcsApiConfig.java` | 配置类（注意目录名是 `conifg`，与 RcsApiConfig 同目录） |
| 2 | `integrate/domain/conn/dto/WcsTaskDto.java` | 下发任务 DTO |
| 3 | `integrate/domain/conn/dto/WcsResultDto.java` | 回调 DTO |
| 4 | `integrate/domain/conn/dto/WcsTaskReturnDto.java` | WCS 响应 DTO |
| 5 | `integrate/domain/conn/dto/WcsPositionDto.java` | 库位同步 DTO |

### 5.2 修改文件（8 个）

| # | 文件 | 改动点 |
|---|---|---|
| 1 | `integrate/enums/ApiConnEnum.java` | 新增 6 个 WCS 枚举 |
| 2 | `conn/impl/ConnApiServiceImpl.java` | 注入 WcsApiConfig；新增 `genCreateWcsTask`/`sendWcsTaskByConnApiHandler`/`doWcsTaskResultBack` |
| 3 | `conn/controller/ConnApiController.java` | 新增 `wcsTaskResultBack` 端点 |
| 4 | `job/service/ConnApiJobService.java` | 新增 `@XxlJob("sendWcsTaskByConnApiHandler")` |
| 5 | 四个分配服务（Inbound/Outbound/Transfer/Count） | `genCreateRcsTask` → `genCreateWcsTask`（6 处调用） |
| 6 | `bas/impl/BasLocationServiceImpl.java` | `updateRcsShelfBoxStatusUrl` 改调 WCS positions 接口 |
| 7 | `logistics/impl/LogisticsInsTaskServiceImpl.java` | `doCancel` 改调 WCS cancel |
| 8 | `wes-server/src/main/resources/application-dev.yml` | 新增 `wcs:` 段 |

---

## 6. 分步改造指令

### Step 1：新增 `WcsApiConfig`

**文件**：`wes-4.82/wes-modules/wes-modules-integrate/src/main/java/com/wes/modules/integrate/conifg/WcsApiConfig.java`

仿 `RcsApiConfig` 编写：

```java
package com.wes.modules.integrate.conifg;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "wcs")
public class WcsApiConfig {
    /** 是否启用 WCS 通道 */
    private Boolean enabled;
    /** WCS IP */
    private String ip;
    /** WCS 端口 */
    private Integer port;
    /** 下发入库任务 */
    private String taskInboundUrl;
    /** 下发出库任务 */
    private String taskOutboundUrl;
    /** 下发移库任务 */
    private String taskMoveUrl;
    /** 取消任务 */
    private String taskCancelUrl;
    /** 空架绑定仓位 */
    private String bindRackUrl;
    /** 托盘绑定空架 */
    private String bindPalletUrl;
    /** 空架解绑仓位 */
    private String unbindRackUrl;
    /** 托盘解绑空架 */
    private String unbindPalletUrl;
    /** 入库默认堆高（可选）：inbound 报文 maxHeight 非必填，WES 无堆高字段；配置后自动下发，未配置则不传（WCS 不限制堆高） */
    private Integer defaultHeight;
    /** 超时毫秒 */
    private Integer timeOut;
    /** 回调地址（WES 侧端点，供配置展示/对账） */
    private String notifyUrl;
}
```

> 注意：若 `enabled=false`，`genCreateWcsTask` 仍可落库，但发送处理器跳过（与 RCS 的 `enabled` 语义一致，参考 `updateRcsShelfBoxStatusUrl` 的 `if (!rcsApiConfig.getEnabled()) return true;` 风格）。

### Step 2：新增 4 个 DTO

**文件 1**：`integrate/domain/conn/dto/WcsTaskDto.java`

```java
package com.wes.modules.integrate.domain.conn.dto;

import lombok.Data;

/** WCS 下发任务 DTO */
@Data
public class WcsTaskDto {
    /** 任务号（= WES 指令号 instr_num，幂等键） */
    private String taskNo;
    /** 源库位编码 */
    private String fromCode;
    /** 目标库位编码（出库/盘点/叫箱场景可省略） */
    private String toCode;
    /** 入库最大堆高（可选，inbound 非必填；不传则不限制） */
    private Integer maxHeight;
}
```

**文件 2**：`integrate/domain/conn/dto/WcsResultDto.java`

```java
package com.wes.modules.integrate.domain.conn.dto;

import lombok.Data;

/** WCS 任务状态回调 DTO */
@Data
public class WcsResultDto {
    /** 任务号（= WES 指令号） */
    private String taskNo;
    /** 任务状态：CREATED/EXECUTING/DONE/FAILED/CANCELLED */
    private String status;
    /** 任务类型：INBOUND/OUTBOUND/MOVE */
    private String taskType;
    /** 源库位 */
    private String fromCode;
    /** 目标库位 */
    private String toCode;
}
```

**文件 3**：`integrate/domain/conn/dto/WcsTaskReturnDto.java`

```java
package com.wes.modules.integrate.domain.conn.dto;

import cn.hutool.core.util.StrUtil;
import lombok.Data;

/** WCS 下发响应 DTO */
@Data
public class WcsTaskReturnDto {
    /** 是否成功 */
    private Boolean success;
    /** 消息（含「已入蓄单池」等场景关键词） */
    private String message;
    /** 失败原因编码（如 OUTBOUND_BUFFER_FULL / NOT_CANCELABLE） */
    private String reason;
    /** 出库自动分配的目标缓存位 */
    private String toCode;
    /** 蓄单池当前池内数量 */
    private Integer poolSize;
    /** 任务号回显 */
    private String taskNo;

    public boolean checkResultSuccessValid() {
        return success != null && success;
    }

    /** 是否已入蓄单池 */
    public boolean isInPool() {
        return checkResultSuccessValid() && StrUtil.contains(message, "已入蓄单池");
    }
}
```

**文件 4**：`integrate/domain/conn/dto/WcsPositionDto.java`

```java
package com.wes.modules.integrate.domain.conn.dto;

import lombok.Data;

/** WCS 库位同步 DTO */
@Data
public class WcsPositionDto {
    /** 仓位编码 */
    private String positionCode;
    /** 托盘/容器编码（pallet 接口用，可空） */
    private String palletCode;
}
```

### Step 3：`ApiConnEnum` 新增 6 个枚举

**文件**：`integrate/enums/ApiConnEnum.java`

在现有枚举（`RCS_MOVE_TASK` 等）之后追加：

```java
/**
 * 下发WCS入库任务
 */
WCS_INBOUND_TASK("wcs_inbound_task", "下发WCS入库任务"),

/**
 * 下发出库任务
 */
WCS_OUTBOUND_TASK("wcs_outbound_task", "下发出库任务"),

/**
 * 下发WCS移库任务
 */
WCS_MOVE_TASK("wcs_move_task", "下发WCS移库任务"),

/**
 * 取消WCS任务
 */
WCS_CANCEL_TASK("wcs_cancel_task", "取消WCS任务"),

/**
 * 修改仓位状态
 */
WCS_UPDATE_SHELF_BOX_STATUS("wcs_update_shelf_box_status", "修改仓位状态"),

/**
 * WCS搬运任务结果回传
 */
WCS_TASK_RESULT_BACK("wcs_task_result_back", "WCS搬运任务结果回传"),
```

### Step 4：`ConnApiServiceImpl` 改造

**文件**：`wes-modules-conn/src/main/java/com/wes/modules/conn/impl/ConnApiServiceImpl.java`

**4.1 注入 WcsApiConfig**（在 `@Autowired private RcsApiConfig rcsApiConfig;` 后追加）：

```java
@Autowired
private WcsApiConfig wcsApiConfig;
```

同时补充 import：`com.wes.modules.integrate.conifg.WcsApiConfig`、`WcsTaskDto`、`WcsResultDto`、`WcsTaskReturnDto`、`WcsPositionDto`。

**4.2 新增 `genCreateWcsTask`**（放在 `genCreateRcsTask` 方法后，仿其结构）：

```java
/**
 * 生成 WCS 任务下发数据（写 t_conn_api）
 * 按指令类型映射到 WCS 三类任务：
 *   IN/CNT_BACK/BACK/OUT_BACK → inbound；OUT/CNT/CALL → outbound；TRF → move
 */
@Override
public ConnApi genCreateWcsTask(LogisticsInsTask logisticsTask, BasLocation sourceLocation, BasLocation targetLocation) {
    String instrType = logisticsTask.getInstrType();
    String sourceCode = StrUtil.isBlank(sourceLocation.getReflectionCode01())
        ? sourceLocation.getLocationCode() : sourceLocation.getReflectionCode01();
    String targetCode = (targetLocation != null && StrUtil.isNotBlank(targetLocation.getReflectionCode01()))
        ? targetLocation.getReflectionCode01()
        : (targetLocation == null ? null : targetLocation.getLocationCode());

    ApiConnEnum apiConnEnum;
    WcsTaskDto dto = new WcsTaskDto();
    dto.setTaskNo(logisticsTask.getInstrNum());
    dto.setFromCode(sourceCode);

    if (LogisticsConst.INS_TASK_TYPE_OUT.equals(instrType)
        || LogisticsConst.INS_TASK_TYPE_CNT.equals(instrType)
        || LogisticsConst.INS_TASK_TYPE_CALL.equals(instrType)) {
        // 出库/盘点/叫箱：目标由 WCS 在出库缓存区自动分配，不传 toCode
        apiConnEnum = ApiConnEnum.WCS_OUTBOUND_TASK;
    } else if (LogisticsConst.INS_TASK_TYPE_TRF.equals(instrType)) {
        // 移库：存储区 → 存储区
        apiConnEnum = ApiConnEnum.WCS_MOVE_TASK;
        dto.setToCode(targetCode);
    } else {
        // 入库(IN) / 回库(BACK/OUT_BACK) / 盘点回库(CNT_BACK)：WCS inbound（含「余料回库」流向）
        apiConnEnum = ApiConnEnum.WCS_INBOUND_TASK;
        dto.setToCode(targetCode);
        // maxHeight 可选：仅在配置 default-height 时才下发
        if (wcsApiConfig.getDefaultHeight() != null) {
            dto.setMaxHeight(wcsApiConfig.getDefaultHeight());
        }
    }

    // 生成接口数据表（from=WES, dest=WCS, 异步待发）
    return this.genConnApiInsert(CommonConst.SYS_WES, CommonConst.SYS_WCS,
        JSONUtil.toJsonStr(dto), null,
        apiConnEnum.getValue(), apiConnEnum.getDesc(), null,
        logisticsTask.getId(), BusinessConst.API_ASYNC_STATUS_CREATE, null);
}
```

> 说明：`INS_TASK_TYPE_OUT/CNT/CALL/BACK/OUT_BACK/CNT_BACK/IN/TRF` 常量均已在 `LogisticsConst` 定义，直接引用，不要手写字符串。

**4.3 新增 `sendWcsTaskByConnApiHandler`**（放在 `sendRcsTaskByConnApiHandler` 后）：

```java
/**
 * XXL-Job 调用：下发 WCS 任务
 * 按 apiCode 路由到 inbound/outbound/move 三个 URL
 */
@Override
public boolean sendWcsTaskByConnApiHandler(ConnApi connApi, LogisticsInsTask logisticsInsTask) {
    if (ObjectUtil.isEmpty(logisticsInsTask)) {
        throw new ServiceException(String.format("未找到可处理的作业指令任务ID|%s，请核实", connApi.getRefId()));
    }
    WcsTaskReturnDto wcsTaskReturnDto = null;
    String flag = CommonConst.API_RESULT.SUCCESS;
    try {
        log.info("下发WCS任务入参数据: {}", connApi.getRequestData());
        String url = resolveWcsUrl(connApi.getApiCode());
        String result = HttpClientUtils.sendPost(wcsApiConfig.getIp(), wcsApiConfig.getPort(), url,
            connApi.getRequestData(), wcsApiConfig.getTimeOut());
        log.info("下发WCS任务返参数据: {}", result);
        wcsTaskReturnDto = JSONUtil.toBean(result, WcsTaskReturnDto.class);
        if (wcsTaskReturnDto.checkResultSuccessValid()) {
            logisticsInsTask.setInstrStatus(LogisticsConst.INS_TASK_STATUS_1); // 已接收
            logisticsInsTask.setNotes("");
            // 蓄单池：指令保持「1 已接收」，等 WCS 回调推进；无需额外动作
            // 出库/盘点/叫箱：WCS 自动分配的目标缓存位回填指令目标位
            if (StrUtil.isNotBlank(wcsTaskReturnDto.getToCode())) {
                logisticsInsTask.setDestinationLocationCode(wcsTaskReturnDto.getToCode());
            }
        } else {
            flag = CommonConst.API_RESULT.ERROR;
            logisticsInsTask.setInstrStatus(LogisticsConst.INS_TASK_STATUS_6); // 异常
            logisticsInsTask.setNotes(StrUtil.blankToDefault(wcsTaskReturnDto.getReason(), wcsTaskReturnDto.getMessage()));
        }
    } catch (Exception e) {
        flag = CommonConst.API_RESULT.ERROR;
        connApi.setNotes(getStackTrace(e).substring(0, 200));
        logisticsInsTask.setNotes(connApi.getNotes());
    } finally {
        connApi.setResponseData(JSONUtil.toJsonStr(wcsTaskReturnDto));
        connApi.setResultFlag(flag);
    }
    return true;
}

/** 按接口编码路由 WCS URL */
private String resolveWcsUrl(String apiCode) {
    if (ApiConnEnum.WCS_INBOUND_TASK.getValue().equals(apiCode)) {
        return wcsApiConfig.getTaskInboundUrl();
    }
    if (ApiConnEnum.WCS_OUTBOUND_TASK.getValue().equals(apiCode)) {
        return wcsApiConfig.getTaskOutboundUrl();
    }
    if (ApiConnEnum.WCS_MOVE_TASK.getValue().equals(apiCode)) {
        return wcsApiConfig.getTaskMoveUrl();
    }
    throw new ServiceException(String.format("不支持的WCS接口编码|%s", apiCode));
}
```

> 注意：失败（含 `OUTBOUND_BUFFER_FULL`/任务号重复等）置「6 异常」；**网络异常不置 6**（保持指令状态不变，由 `doReset` 手工重置后重发），与现有 RCS 发送器行为一致。

**4.4 新增 `doWcsTaskResultBack`**（放在 `doRcsTaskResultBack` 后）：

```java
/**
 * WCS 任务状态回调处理
 * status 映射：CREATED→1、EXECUTING→3、DONE→4、FAILED→6、CANCELLED→5
 * 前序校验（WCS 无「已派发」状态，链路为 1→3→终态）：
 *   EXECUTING 要求当前 1 或 3；终态要求当前 1/2/3；已是更终状态则幂等返回
 */
@Override
public LogisticsInsTask doWcsTaskResultBack(WcsResultDto wcsResultDto, LogisticsInsTask logisticsInsTask) {
    logisticsInsTask = logisticsInsTaskMapper.selectOne(new LambdaQueryWrapper<LogisticsInsTask>()
        .eq(LogisticsInsTask::getInstrNum, wcsResultDto.getTaskNo()));
    if (ObjectUtil.isEmpty(logisticsInsTask)) {
        throw new ServiceException(String.format("未找到该作业指令任务|%s的数据，请核实", wcsResultDto.getTaskNo()));
    }

    String status = wcsResultDto.getStatus();
    Integer current = logisticsInsTask.getInstrStatus();

    if ("CREATED".equals(status)) {
        // 任务已受理：1 已接收；若已在 1 直接幂等返回
        if (LogisticsConst.INS_TASK_STATUS_1.equals(current) || current == null) {
            logisticsInsTask.setInstrStatus(LogisticsConst.INS_TASK_STATUS_1);
            return logisticsInsTask;
        }
        throw new ServiceException(String.format("该作业指令|%s状态不为已接收，请核实", wcsResultDto.getTaskNo()));
    }
    if ("EXECUTING".equals(status)) {
        if (LogisticsConst.INS_TASK_STATUS_1.equals(current) || LogisticsConst.INS_TASK_STATUS_3.equals(current)) {
            logisticsInsTask.setInstrStatus(LogisticsConst.INS_TASK_STATUS_3); // 处理中
            return logisticsInsTask;
        }
        throw new ServiceException(String.format("该作业指令|%s状态不为已接收/处理中，请核实", wcsResultDto.getTaskNo()));
    }
    if ("DONE".equals(status)) {
        if (LogisticsConst.INS_TASK_STATUS_4.equals(current)) {
            return logisticsInsTask; // 幂等：已完成的重复回调
        }
        if (LogisticsConst.INS_TASK_STATUS_1.equals(current) || LogisticsConst.INS_TASK_STATUS_2.equals(current)
            || LogisticsConst.INS_TASK_STATUS_3.equals(current)) {
            logisticsInsTask.setInstrStatus(LogisticsConst.INS_TASK_STATUS_4);
            logisticsInsTask.setWmsStatus(LogisticsConst.INS_TASK_WMS_STATUS_READ);
            return icommonService.handleInsTaskResultBack(logisticsInsTask, LogisticsConst.INS_TASK_STATUS_4);
        }
        throw new ServiceException(String.format("该作业指令|%s状态异常，无法完成，请核实", wcsResultDto.getTaskNo()));
    }
    if ("FAILED".equals(status)) {
        logisticsInsTask.setInstrStatus(LogisticsConst.INS_TASK_STATUS_6); // 异常
        logisticsInsTask.setNotes(wcsResultDto.getTaskType());
        return logisticsInsTask;
    }
    if ("CANCELLED".equals(status)) {
        if (LogisticsConst.INS_TASK_STATUS_5.equals(current)) {
            return logisticsInsTask; // 幂等
        }
        if (LogisticsConst.INS_TASK_STATUS_1.equals(current) || LogisticsConst.INS_TASK_STATUS_2.equals(current)
            || LogisticsConst.INS_TASK_STATUS_3.equals(current)) {
            logisticsInsTask.setInstrStatus(LogisticsConst.INS_TASK_STATUS_5);
            logisticsInsTask.setWmsStatus(LogisticsConst.INS_TASK_WMS_STATUS_READ);
            return icommonService.handleInsTaskResultBack(logisticsInsTask, LogisticsConst.INS_TASK_STATUS_5);
        }
        throw new ServiceException(String.format("该作业指令|%s状态异常，无法取消，请核实", wcsResultDto.getTaskNo()));
    }
    return logisticsInsTask;
}
```

> 若接口 `IConnApiService` 需要同步增加三个方法声明（`genCreateWcsTask`、`sendWcsTaskByConnApiHandler`、`doWcsTaskResultBack`），在 `IConnApiService.java` 对应位置补充。

### Step 5：`ConnApiController` 新增回调端点

**文件**：`wes-modules-conn/src/main/java/com/wes/modules/conn/controller/ConnApiController.java`

仿现有 `rcsTaskResultBack` 端点（170-196 行）的**完整结构**（含 `handleSuccess`/`handleRcsException` 辅助方法）新增：

```java
/**
 * <WCS指令任务回传>
 */
@PostMapping("/wcsTaskResultBack")
public WcsTaskReturnDto wcsTaskResultBack(@RequestBody @Valid WcsResultDto wcsResultDto) {
    log.info("WCS指令任务回传：入参{}", JSONUtil.toJsonStr(wcsResultDto));
    String successFlag = BusinessConst.API_RESULT_SUCCESS;
    if (ObjectUtil.isEmpty(wcsResultDto)) {
        throw new ServiceException("传输有效内容为空");
    }
    WcsTaskReturnDto wcsTaskReturnDto = new WcsTaskReturnDto();
    LogisticsInsTask logisticsInsTask = new LogisticsInsTask();
    try {
        logisticsInsTask = iConnApiService.doWcsTaskResultBack(wcsResultDto, logisticsInsTask);
        handleSuccess(wcsTaskReturnDto);
    } catch (ServiceException e) {
        ApiErrorCodeEnum.SERVICE_EXCEPTION.setDesc(e.getMessage());
        successFlag = handleWcsException(wcsTaskReturnDto, logisticsInsTask, e.getClass().getSimpleName(), ApiErrorCodeEnum.SERVICE_EXCEPTION);
    } catch (NullPointerException e) {
        successFlag = handleWcsException(wcsTaskReturnDto, logisticsInsTask, e.getClass().getSimpleName(), ApiErrorCodeEnum.NULL_POINTER_EXCEPTION);
    } catch (JSONException e) {
        successFlag = handleWcsException(wcsTaskReturnDto, logisticsInsTask, e.getClass().getSimpleName(), ApiErrorCodeEnum.FORMATTING_ERROR);
    } catch (Exception e) {
        successFlag = handleWcsException(wcsTaskReturnDto, logisticsInsTask, e.getClass().getSimpleName(), ApiErrorCodeEnum.INTERNAL_ERROR);
    }
    // 接口日志记录（from=WCS, dest=WES, 回传记录），与 rcsTaskResultBack 末尾一致
    return wcsTaskReturnDto;
}
```

> 1. `handleSuccess(WcsTaskReturnDto)`：复用现有私有方法（返回类型兼容即可），否则仿写，置 `success=true`；
> 2. `handleWcsException(...)`：仿现有 `handleRcsException` 编写，置 `success=false`、`message=错误描述`，并记录 `t_conn_api` 回传数据（`from_system=WCS`、`dest_system=WES`、`apiCode=WCS_TASK_RESULT_BACK`）；
> 3. 请求体字段与 `rcsTaskResultBack` 不同（`taskNo/status/taskType/fromCode/toCode`），务必新写方法，**不要复用 RCS 的 DTO**。

### Step 6：`ConnApiJobService` 新增 XXL-Job 处理器

**文件**：`wes-modules-job/src/main/java/com/wes/modules/job/service/ConnApiJobService.java`

仿现有 `sendRcsTaskByConnApiHandler` 新增（轮询条件改为 `dest_system=WCS`）：

```java
/**
 * <下发任务到WCS>
 */
@XxlJob("sendWcsTaskByConnApiHandler")
public void sendWcsTaskByConnApiHandler() {
    XxlJobHelper.log("-----------sendWcsTaskByConnApiHandler  start-----------");
    Page<ConnApi> page = new Page<>();
    page.setCurrent(1);
    page.setSize(50);

    Page<ConnApi> connApiHisPage = iConnApiService.page(page, new QueryWrapper<ConnApi>()
            .eq("from_system", CommonConst.SYS_WES)
            .eq("dest_system", CommonConst.SYS_WCS)
            .eq("async_status", CommonConst.API_ASYNC_STATUS.CREATE)
    );

    List<ConnApi> connApiHisList = connApiHisPage.getRecords();
    if (connApiHisList.isEmpty()) {
        XxlJobHelper.log("-----------sendWcsTaskByConnApiHandler  end-----------");
        return;
    }
    List<ConnApi> connApiList = new ArrayList<>();
    for (ConnApi connApi : connApiHisList) {
        LogisticsInsTask logisticsInsTask = null;
        try {
            logisticsInsTask = iLogisticsInsTaskService.getById(connApi.getRefId());
            iConnApiService.sendWcsTaskByConnApiHandler(connApi, logisticsInsTask);
        } catch (NullPointerException e) {
            XxlJobHelper.log(e);
            XxlJobHelper.handleFail();
            connApi.setResultFlag(CommonConst.API_RESULT.ERROR);
            connApi.setNotes("空指针异常");
            log.error("sendWcsTaskByConnApiHandler -> NullPointerException：{}", JSONUtil.toJsonStr(e.getStackTrace()));
        } catch (Exception e) {
            XxlJobHelper.log(e);
            XxlJobHelper.handleFail();
            connApi.setResultFlag(CommonConst.API_RESULT.ERROR);
            connApi.setNotes(getStackTrace(e).substring(0, 200));
            log.error("sendWcsTaskByConnApiHandler -> Exception：", e);
        } finally {
            connApi.setAsyncStatus(CommonConst.API_ASYNC_STATUS.READ);
            connApiList.add(connApi);
            if (ObjectUtil.isNotEmpty(logisticsInsTask)) {
                logisticsInsTask.setNotes(connApi.getNotes());
                iLogisticsInsTaskService.updateById(logisticsInsTask);
            }
        }
    }
    iConnApiService.updateBatchById(connApiList);
    XxlJobHelper.log("-----------sendWcsTaskByConnApiHandler  end-----------");
}
```

> 新增处理器，**不动现有 RCS 处理器**（保留 RCS 通道到验收）。

### Step 7：四个分配服务替换调用点（共 6 处）

原则：`genCreateRcsTask` → `genCreateWcsTask`，**其余上下文不动**。逐一修改（先确认目标代码与下列行号一致再改）：

**7.1 `InboundAllocationServiceImpl`（`wes-modules-inbound`）**
- 入库上架（约 777 行）：`genCreateRcsTask(logisticsTask, dockStation, targetLocation)` → `genCreateWcsTask(...)`；`IN` 类型映射为 inbound，`fromCode=dockStation`、`toCode=targetLocation`、maxHeight 可选（配置 `wcs.default-height` 才下发）；
- 叫箱（约 381 行）：`genCreateRcsTask(logisticsInsTaskSave, sourceBasLocation, targetBasLocation)` → `genCreateWcsTask(...)`；`CALL` 类型映射为 outbound，**只传 fromCode**（targetBasLocation 会被忽略，WCS 自动分配）。

**7.2 `OutboundAllocationServiceImpl`（`wes-modules-outbound`）**
- 出库下架（约 1088 行）：`genCreateRcsTask(logisticsTask, sourceLocation, targetLocation)` → `genCreateWcsTask(...)`；`OUT` 映射 outbound，只传 fromCode；
- 出库回库 OUT_BACK（约 552 行）：`genCreateRcsTask(logisticsInsTask, sourceLocation, targetLocation)` → `genCreateWcsTask(...)`；`OUT_BACK` 映射 inbound（余料回库），fromCode=缓存区、toCode=库位。

**7.3 `TransferAllocationServiceImpl`（`wes-modules-transfer`）**
- 移库（约 443 行）：`genCreateRcsTask(logisticsInsTask, sourceBasLocation, targetBasLocation)` → `genCreateWcsTask(...)`；`TRF` 映射 move。

**7.4 `CountAllocationServiceImpl`（`wes-modules-count`）**
- 盘点下架 CNT（约 952 行）：`genCreateRcsTask(logisticsInsTask, sourceLocation, targetLocation)` → `genCreateWcsTask(...)`；`CNT` 映射 outbound，只传 fromCode（盘点目标为出库缓存区，由 WCS 分配）；
- 盘点回库 CNT_BACK（约 750 行）：`genCreateRcsTask(logisticsInsTask, sourceLocation, targetLocation)` → `genCreateWcsTask(...)`；`CNT_BACK` 映射 inbound。

> 完成后搜索确认整个项目 `genCreateRcsTask(` 调用点**只剩** `ConnApiServiceImpl` 定义处（其他 6 处全部替换）。`genCreateRcsTask` 方法本身**保留不删**（RCS 通道验收前可能回退）。

### Step 8：库位同步改造（`BasLocationServiceImpl`）

**文件**：`wes-modules-bas/src/main/java/com/wes/modules/bas/impl/BasLocationServiceImpl.java`

将 `updateRcsShelfBoxStatusUrl(String binCode, String useStatus)`（约 371 行）改为调 WCS positions 接口。核心逻辑：

```java
@Override
public boolean updateRcsShelfBoxStatusUrl(String binCode, String useStatus) {
    if (!wcsApiConfig.getEnabled()) {
        return true;
    }
    // 按 useStatus 分流：OCCUPIED → 绑定；FREE → 解绑
    String url;
    WcsPositionDto dto = new WcsPositionDto();
    dto.setPositionCode(binCode);
    if ("OCCUPIED".equals(useStatus)) {
        url = wcsApiConfig.getBindRackUrl();
    } else {
        url = wcsApiConfig.getUnbindRackUrl();
    }
    String requestData = JSONUtil.toJsonStr(dto);
    String result = HttpClientUtils.sendPost(wcsApiConfig.getIp(), wcsApiConfig.getPort(), url, requestData, wcsApiConfig.getTimeOut());
    WcsTaskReturnDto wcsTaskReturnDto = JSONUtil.toBean(result, WcsTaskReturnDto.class);

    // 保存接口调用信息（dest=WCS）
    ConnApi connApi = iConnApiService.genConnApiInsert(CommonConst.SYS_WES, CommonConst.SYS_WCS,
        JSONUtil.toJsonStr(dto), result,
        ApiConnEnum.WCS_UPDATE_SHELF_BOX_STATUS.getValue(), ApiConnEnum.WCS_UPDATE_SHELF_BOX_STATUS.getDesc(),
        wcsTaskReturnDto.checkResultSuccessValid() ? CommonConst.API_RESULT.SUCCESS : CommonConst.API_RESULT.ERROR,
        null, BusinessConst.API_ASYNC_STATUS_READ, null);
    iConnApiService.save(connApi);
    return wcsTaskReturnDto.checkResultSuccessValid();
}
```

> 依赖注入：该类当前注入的是 `RcsApiConfig`（字段名可能为 `rcsApiConfig`），需改为注入 `WcsApiConfig`，并同步修改类内其他引用 `rcsApiConfig` 的地方（搜索该类全部 `rcsApiConfig` 引用）。
> `bind-pallet/unbind-pallet` 为预留（带托盘场景），本次不接调用点，但配置与枚举已含。

### Step 9：取消改造（`LogisticsInsTaskServiceImpl`）

**文件**：`wes-modules-logistics/src/main/java/com/wes/modules/logistics/impl/LogisticsInsTaskServiceImpl.java`

`doCancel`（约 212 行）中调用取消接口的段落改为：

```java
// 调用取消任务接口（WCS）
Map<String, String> param = new HashMap<>();
param.put("taskNo", logisticsInsTask.getInstrNum());
String requestData = JSONUtil.toJsonStr(param);
String result = HttpClientUtils.sendPost(wcsApiConfig.getIp(), wcsApiConfig.getPort(), wcsApiConfig.getTaskCancelUrl(), requestData, wcsApiConfig.getTimeOut());
WcsTaskReturnDto wcsTaskReturnDto = JSONUtil.toBean(result, WcsTaskReturnDto.class);
if (wcsTaskReturnDto.checkResultSuccessValid()) {
    return ResultR.isOK("取消成功");
}
// 不可取消（NOT_CANCELABLE）等情况
return ResultR.isOK("取消失败:" + StrUtil.blankToDefault(wcsTaskReturnDto.getReason(), wcsTaskReturnDto.getMessage()));
```

> 同步处理：该类注入 `RcsApiConfig` → 增加 `WcsApiConfig` 注入（RCS 注入可保留，仅新增）。取消成功后会收到 `CANCELLED` 回调（幂等已由 `doWcsTaskResultBack` 处理）。

### Step 10：配置 `application-dev.yml`

**文件**：`wes-server/src/main/resources/application-dev.yml`

在 `rcs:` 配置段（235-246 行）**之后**新增：

```yaml
wcs:
  enabled: true
  ip: 192.168.1.85            # WCS 实际 IP
  port: 8080                   # WCS 实际端口
  task-inbound-url: /api/wms/tasks/inbound
  task-outbound-url: /api/wms/tasks/outbound
  task-move-url: /api/wms/tasks/move
  task-cancel-url: /api/wms/tasks/cancel
  bind-rack-url: /api/wms/positions/bind-rack
  bind-pallet-url: /api/wms/positions/bind-pallet
  unbind-rack-url: /api/wms/positions/unbind-rack
  unbind-pallet-url: /api/wms/positions/unbind-pallet
  # default-height: 1            # 入库默认堆高（可选）：配置后 inbound 报文携带 maxHeight；不配置则不传（WCS 不限制堆高）
  time-out: 3000
  notify-url: http://<wes-ip>:<wes-port>/conn/connApi/wcsTaskResultBack
```

> 若 `application.yml` 也有 `rcs:` 段，同步补充 `wcs:` 段（占位配置）。**`rcs.enabled` 本轮保持 `false` 以外的原值，验收通过后再置 `false`**。

### Step 11：验证编译与残留检查

- 编译：`mvn -pl wes-server -am compile`（或 IDE 编译），确保无编译错误、无未使用 import 警告残留；
- 搜索 `genCreateRcsTask(` 确认 6 处调用点已替换；
- 搜索 `rcsApiConfig` 确认仅 `ConnApiServiceImpl`（发送器）与 `LogisticsInsTaskServiceImpl`（doCancel，可保留）等 RCS 链路仍引用，业务分配服务已无引用；
- 新增的 `WcsApiConfig` 与 4 个 DTO 的 package 路径与 import 一致。

---

## 7. 状态回写与幂等规则（验收时重点核对）

| 场景 | 预期行为 |
|---|---|
| 下发成功（WCS 接受） | 指令 → 1 已接收，`t_conn_api.result_flag=SUCCESS` |
| 入蓄单池 | 指令保持 1，等回调；`t_conn_api` 记录响应含「已入蓄单池」 |
| 下发失败（`OUTBOUND_BUFFER_FULL` 等） | 指令 → 6 异常，`notes` 记录 reason/message |
| 网络异常 | 指令状态不变，`t_conn_api.result_flag=ERROR`，`doReset` 后重发 |
| 回调 `CREATED` | 指令 → 1（幂等：已是 1 直接返回） |
| 回调 `EXECUTING` | 指令 → 3（前置：当前 1 或 3） |
| 回调 `DONE` | 指令 → 4 + `wms_status=read` + `handleInsTaskResultBack`（幂等：已是 4 直接返回） |
| 回调 `FAILED` | 指令 → 6 |
| 回调 `CANCELLED` | 指令 → 5 + `wms_status=read` + `handleInsTaskResultBack`（幂等：已是 5 直接返回） |
| 乱序回调 | 状态回退 / 跳级 → 抛 ServiceException，WCS 端按业务失败记录 |
| 出库/盘点/叫箱成功 | 响应 `toCode` 回填指令 `destinationLocationCode` |

---

## 8. 验收清单

1. `IN` 入库：WCS 收到 `INBOUND` 任务，`fromCode/toCode` 正确；`maxHeight` 按配置（未配置则不携带，WCS 缺省不限制堆高），WES 指令 1；
2. `OUT` 出库：WCS 收到 `OUTBOUND` 任务，仅 `fromCode`，响应 `toCode` 回填，指令 1；
3. `TRF` 移库：WCS 收到 `MOVE` 任务，`fromCode+toCode`；
4. `CNT` 盘点：WCS 收到 `OUTBOUND`（目标自动分配为出库缓存区）；
5. `CNT_BACK/BACK/OUT_BACK` 回库：WCS 收到 `INBOUND`（余料回库），`fromCode=缓存区、toCode=库位`；
6. `CALL` 叫箱：WCS 收到 `OUTBOUND`，仅 `fromCode`；
7. 回调链路：`CREATED→EXECUTING→DONE` 驱动指令 `1→3→4`，`DONE` 触发库存/容器联动；
8. 取消：未取货可取消（`CANCELLED` 回调到位）；已取货返回 `NOT_CANCELABLE`；
9. 库位同步：绑定/解绑成功，`t_conn_api` 有 `dest=WCS` 记录；
10. 蓄单池：入库任务入池后出池执行，回调推进至完成；
11. `rcs.enabled=false` 后无任何 RCS 调用残留（验收最后执行）；
12. 编译无错误，`genCreateRcsTask(` 项目级搜索仅剩定义处。

---

## 9. 易错点提示（给执行 AI）

1. **`WcsApiConfig` 的目录是 `conifg`（拼写如此）**，与 `RcsApiConfig` 同目录，不要"顺手"改正确拼写导致包路径不一致；
2. **`OUT/CNT/CALL` 三个类型下发的报文不得携带 `toCode`**（调用处传入的 targetLocation 必须忽略），否则 WCS 出库接口不接收该字段（接口只认 `taskNo/fromCode`）；
3. **回库类（`BACK/OUT_BACK/CNT_BACK`）必须走 `inbound`，不能走 `move`**——WCS `move` 只允许 `STORAGE→STORAGE`，回库的源是出库缓存区，会被区域校验拒绝；
4. `inbound` 报文的 `maxHeight` **非必填**（WCS 已支持缺省，不传则不限制堆高）；WES 没有堆高字段，仅在配置 `wcs.default-height` 时才下发该值；
5. 回调 DTO 字段是 `taskNo`，**不是** `batchNumber`；状态值是字符串 `CREATED/EXECUTING/DONE/FAILED/CANCELLED`，**不是**数字；
6. 库位编码取 `reflectionCode01`（非空时），与 `genCreateRcsTask` 现有逻辑保持一致；
7. `genCreateRcsTask` 方法与 RCS 发送器**保留**（回退/下线需人工确认），只替换调用点；
8. 不要改动 `IcommonService.handleInsTaskResultBack` 与 `t_conn_api` 表结构；
9. 类内替换注入时，注意该类可能还有其他 `rcsApiConfig` 引用（如 `updateRcsShelfBoxStatusUrl` 的 enabled 判断），逐一核对；
10. 新增 XXL-Job 后需在 XXL-Job 调度中心注册任务（`sendWcsTaskByConnApiHandler`），否则不会自动轮询。
