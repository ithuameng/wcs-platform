# WES（WMS）与 WCS 平台集成设计文档

| 项目 | 内容 |
|---|---|
| 版本 | v1.0 |
| 日期 | 2026-08-23 |
| 状态 | 设计评审 |
| 决策 | ① 彻底替换 RCS 通道（WES 不再直连 RCS）；② WES 与 WCS 库位编码一致 |

---

## 1. 背景与目标

### 1.1 背景

- **WES**（`D:/projects/wes-4.82`）：RuoYi-Vue-Plus 体系的仓储执行系统，负责入库/出库/移库/盘点等业务指令管理，目前通过 `rcs.*` 配置直连 RCS 下发 AGV 搬运任务。
- **WCS**（`D:/projects/wcs-platform`）：仓储控制系统，负责任务编排、AGV 调度、库位管理，已提供面向 WMS 的标准化接口（`/api/wms/*`）与可靠回调（出站通知）能力。

### 1.2 目标

将 WES 的 AGV 作业通道从 RCS 直连切换为对接 WCS，由 WCS 统一承担任务编排与设备调度，实现：

1. WES 作业指令（入库/出库/移库/盘点）通过 HTTP 下发至 WCS；
2. WCS 任务状态通过可靠回调主动回写 WES，驱动 WES 指令状态机与库存业务联动；
3. WES 库位占用/释放状态同步至 WCS；
4. **彻底下线 RCS 直连通道**（保留代码改造迁移，不保留双通道）。

### 1.3 非目标

- 不改变 WES 的入库/出库业务单据流程（分配、库存、容器管理）；
- 不涉及 WCS 内部编排与 RCS 对接逻辑改造（WCS 侧仅需鉴权加固，见 §11）。

---

## 2. 总体架构

```
┌─────────────────────────────────────────────────────────────┐
│                         WES（WMS）                          │
│  ┌──────────────┐  ┌──────────────────────┐                 │
│  │ 业务模块      │  │ 对接层（本次改造核心）  │                 │
│  │ 入库/出库/移库 │→│ t_conn_api 异步通道    │                 │
│  │ 盘点/库存/库位│  │ + XXL-Job 轮询下发     │                 │
│  └──────────────┘  │ + HTTP 回调接收端点    │                 │
│                     └──────────┬───────────┘                 │
└────────────────────────────────┼─────────────────────────────┘
                                 │ HTTP JSON（taskNo 强关联）
                                 ▼
┌─────────────────────────────────────────────────────────────┐
│                  WCS（仓储控制系统）                          │
│  /api/wms/tasks/*（接收任务）  /api/wms/positions/*（库位同步）│
│  蓄单池 / 编排 / AGV 调度 / 资源锁                            │
│  可靠回调（失败重试、指数退避） → POST WES 回调端点            │
└─────────────────────────────────────────────────────────────┘
```

- **数据强关联**：WES 作业指令号 `instr_num` 作为 WCS 任务号 `taskNo`，全程一致，可双向追溯。
- **库位编码**：两边编码规则一致，`location_code` / `reflection_code01` 直接作为 WCS `fromCode/toCode`。

---

## 3. 对接接口总览

| 方向 | 接口 | 说明 |
|---|---|---|
| WES → WCS | `POST /api/wms/tasks/inbound` | 下发入库任务 |
| WES → WCS | `POST /api/wms/tasks/outbound` | 下发出库任务 |
| WES → WCS | `POST /api/wms/tasks/move` | 下发移库任务 |
| WES → WCS | `POST /api/wms/tasks/cancel` | 取消任务 |
| WES → WCS | `POST /api/wms/positions/bind-rack` | 空架绑定仓位 |
| WES → WCS | `POST /api/wms/positions/bind-pallet` | 托盘绑定空架 |
| WES → WCS | `POST /api/wms/positions/unbind-rack` | 空架解绑仓位 |
| WES → WCS | `POST /api/wms/positions/unbind-pallet` | 托盘解绑空架 |
| WCS → WES | `POST /conn/connApi/wcsTaskResultBack` | WCS 可靠回调（任务状态回写，本次新增） |

---

## 4. WES → WCS 任务下发

### 4.1 请求报文（WES 出站）

统一 `Content-Type: application/json`。

**入库任务** `POST /api/wms/tasks/inbound`

```json
{
  "taskNo": "INS260823000001",
  "fromCode": "DOCK_01",
  "toCode": "A-01-01-01",
  "maxHeight": 4
}
```

| 字段 | 必填 | 说明 |
|---|---|---|
| taskNo | 是 | WES `instr_num` |
| fromCode | 是 | 源库位（入库口/缓存口） |
| toCode | 是 | 目标库位 |
| maxHeight | 否 | 入库最大堆高（整数），可选；不传则不限制最大堆高 |

**出库任务** `POST /api/wms/tasks/outbound`

```json
{
  "taskNo": "INS260823000002",
  "fromCode": "B-02-03-01"
}
```

> 目标仓位由 WCS 在出库缓存区自动分配，响应中返回 `toCode`。

**移库任务** `POST /api/wms/tasks/move`

```json
{
  "taskNo": "INS260823000003",
  "fromCode": "C-01-02-01",
  "toCode": "C-03-01-01",
  "maxHeight": 3
}
```

> `maxHeight` 可省略。

**取消任务** `POST /api/wms/tasks/cancel`

```json
{ "taskNo": "INS260823000001" }
```

### 4.2 响应报文（WCS 返回）

统一为 `Map<String,Object>`，核心字段：

```json
{
  "success": true,
  "message": "入库任务已下发: INS260823000001",
  "taskNo": "INS260823000001",
  "taskType": "INBOUND",
  "totalSteps": 3
}
```

**特殊响应场景（WES 必须识别）：**

| 场景 | 响应特征 | WES 处理 |
|---|---|---|
| 任务入蓄单池（未即时下发） | `success:true`，`message` 含「已入蓄单池」，含 `poolSize` | 指令保持「1 已接收」，等待 WCS 回调推进 |
| 出库缓存区已满 | `success:false`，`message` 含「已生成腾位任务」，`reason:"OUTBOUND_BUFFER_FULL"`，`taskNo` 为 VACATE 任务号 | 指令置「6 异常」，提示业务稍后重试 |
| 任务号重复 | `success:false`，`message` 含「任务号重复」 | 指令置「6 异常」，人工排查 |
| 源/目标库位非法 | `success:false`，`message` 含校验原因 | 指令置「6 异常」 |

### 4.3 WES 现有 RCS 协议 → WCS 协议映射

| WES 现有（RCS） | 改造为（WCS） |
|---|---|
| `rcs-add-order-url: /external/order/add?token=z247` | `wcs-add-task-url: /api/wms/tasks/inbound`（按任务类型路由 in/out/move） |
| `RcsTaskDto{batchNumber, type, sourceCode, targetCode}` | `WcsTaskDto{taskNo, fromCode, toCode, maxHeight}` |
| 发送 `HttpClientUtils.sendPost(ip, port, url, data, timeout)` | 同一工具类，`wcs.*` 配置的 ip/port/url |
| 回传状态数字 `0-7` | 回调状态字符串 `CREATED/EXECUTING/DONE/FAILED/CANCELLED` |

### 4.4 WES 任务指令 ↔ WCS 任务类型映射

WES 8 类作业指令与 WCS 三种任务类型的完整映射关系（区域流向依据：WCS `TaskFlowRules` 默认规则）：

| WES 指令类型（`instr_type`） | 业务场景 | 源 → 目标（WCS 区域） | WCS 接口 / 任务类型 | 报文要点 |
|---|---|---|---|---|
| `IN` 入库 | 上架 | `INBOUND_BUFFER → STORAGE` | `inbound` / `INBOUND` | `fromCode`=入库口/缓存口，`toCode`=目标库位，`maxHeight` 可选（不传则不限制） |
| `OUT` 出库 | 下架 | `STORAGE → OUTBOUND_BUFFER` | `outbound` / `OUTBOUND` | 仅传 `fromCode`=库位，目标由 WCS 自动分配，响应回 `toCode` |
| `TRF` 移库 | 库位移库 | `STORAGE → STORAGE` | `move` / `MOVE` | `fromCode`+`toCode` 均为库位，`maxHeight` 可选 |
| `CNT` 盘点 | 盘点下架 | `STORAGE → OUTBOUND_BUFFER` | `outbound` / `OUTBOUND` | 盘点目标为出库缓存区（WES `OUT-001`），目标由 WCS 分配 |
| `CNT_BACK` 盘点回库 | 盘点回库 | `OUTBOUND_BUFFER → STORAGE` | `inbound` / `INBOUND` | 对应 WCS 内置「余料回库」流向 |
| `BACK` 回库 | 缓存区回库 | `OUTBOUND_BUFFER → STORAGE` | `inbound` / `INBOUND` | 对应 WCS 内置「余料回库」流向 |
| `OUT_BACK` 出库回库 | 出库剩余回库 | `OUTBOUND_BUFFER → STORAGE` | `inbound` / `INBOUND` | 对应 WCS 内置「余料回库」流向 |
| `CALL` 叫箱 | 叫箱到出库缓存区 | `STORAGE → OUTBOUND_BUFFER` | `outbound` / `OUTBOUND` | 目标由 WCS 分配 |

**映射原则与约束：**

1. **全覆盖无需新增 WCS 任务类型**：WES 8 类指令本质均为「源位置 → 目标位置」的点对点搬运，映射到 WCS 的 `inbound/outbound/move` 三个任务类型即可全部覆盖；
2. **回库类（`BACK/OUT_BACK/CNT_BACK`）走 `inbound`，不走 `move`**：WCS `move` 在默认 `TaskFlowRules` 下仅支持 `STORAGE → STORAGE`（`sourceZones=[STORAGE]`、`targetZones=[STORAGE]`），无法表达「缓存区 → 库位」；而 `inbound` 内置「余料回库」流向（`sourceZones` 含 `OUTBOUND_BUFFER`），语义完全匹配；
3. **盘点（`CNT`）与叫箱（`CALL`）走 `outbound`**：目标为出库缓存区（WES `OUT-001` 区域），与出库共享同一批缓存位；WCS `outbound` 的 `STORAGE → OUTBOUND_BUFFER` 流向匹配；
4. **出库/盘点/叫箱的目标位不再由 WES 指定**：`outbound` 接口仅传 `fromCode`，目标缓存位由 WCS 自动分配（响应 `toCode`），WES 需以响应回填容器目标位（`le_destination_code`）；
5. **区域类型对齐（数据配置，非代码）**：WCS 区域校验按 `TaskFlowRules` 执行，要求 WES 区域与 WCS 区域类型一致——出库缓存区/接驳台（`OUT-001`）初始化为 `OUTBOUND_BUFFER`，库位初始化为 `STORAGE`，否则下发将被区域校验拒绝；
6. **蓄单池影响范围**：`inbound/outbound` 参与蓄单池（可能收到「已入蓄单池」响应），`move` 直接编排不入池；映射后除 `TRF` 外均可能受蓄单池影响。

---

## 5. WCS → WES 状态回调

### 5.1 回调机制（WCS 侧，已具备）

- WCS 通过 `wms.callback.*` 配置出站通知（`ReliableCallbackService`），仅对 **WMS 下发**的任务（`source=WMS`）回写；
- 报文 `POST {url}`，JSON：

```json
{
  "taskNo": "INS260823000001",
  "status": "DONE",
  "taskType": "INBOUND",
  "fromCode": "DOCK_01",
  "toCode": "A-01-01-01"
}
```

- **成功判定**：WCS 解析响应体，若 `success=false` 视为 WES 业务失败（WCS 记录 FAILED，需人工重试）；其余（含无响应体）视为成功；
- **可靠性**：发送失败落 PENDING 表，退避重试 30s/60s/120s/300s/600s，超过 `maxRetries`（默认 5）转 ABANDONED 并告警；以 `(task_no, task_status)` 唯一索引幂等。

### 5.2 状态映射（WCS status → WES instr_status）

| WCS `status` | WES `instr_status` | 说明 |
|---|---|---|
| `CREATED` | 1 已接收 | 任务已受理（含蓄单池出池后） |
| `EXECUTING` | 3 处理中 | 已派发 AGV 执行 |
| `DONE` | 4 完成 | 触发 `handleInsTaskResultBack` 库存联动，`wms_status=read` |
| `FAILED` | 6 异常 | 记录 `notes` 为 WCS 失败原因 |
| `CANCELLED` | 5 取消 | 触发 `handleInsTaskResultBack` 取消联动，`wms_status=read` |

> 对比现有 `doRcsTaskResultBack`：RCS 回传为数字 0-7（2 已派发/3 处理中），WCS 回传为字符串，且无独立「已派发」状态（`CREATED`/`EXECUTING` 足以驱动 WES 状态机）。
> 回调可能乱序到达，WES 端点需做**状态顺序校验**（沿用现有 `doRcsTaskResultBack` 的严格前序校验：1→2→3→4/5/6）。

### 5.3 WES 回调端点（本次新增）

**端点**：`POST /conn/connApi/wcsTaskResultBack`

**请求 DTO**：`WcsResultDto{taskNo, status, taskType, fromCode, toCode}`

**处理流程**（复用 `doRcsTaskResultBack` 骨架）：

1. 按 `taskNo`（=`instr_num`）查询 `t_logistics_ins_task`，不存在则返回业务失败；
2. 按 §5.2 映射状态并校验前序状态；
3. 终态（4/5）调用 `IcommonService.handleInsTaskResultBack` 完成库存/分配/容器联动；
4. 返回 `{"success":true,"code":200,"msg":"操作成功"}`。

**幂等**：WCS 可靠回调有重试，WES 端点以「`taskNo` 已处于相同或更终状态则直接返回成功」实现幂等（对已处理过的 DONE 重复回调不重复扣库存）。

### 5.4 蓄单池联动

- WCS 蓄单池开启时，入库/出库任务先入池（WES 收到「已入蓄单池」响应）；
- 池化订单出池执行后，WCS 按步骤推进回调 `CREATED → EXECUTING → DONE`，WES 据此推进指令状态；
- WES 无需感知池化细节，仅按回调推进即可。

---

## 6. 库位状态同步

WES 在容器（LE）绑定/解绑库位时同步 WCS，复用现有「修改仓位状态」触发点（现调 `rcs-update-shelf-box-Status-url`，改为调 WCS 四个 positions 接口）。

| 场景 | WCS 接口 | 报文 |
|---|---|---|
| 空架绑定仓位 | `bind-rack` | `{"positionCode":"A-01-01-01"}` |
| 托盘绑定空架 | `bind-pallet` | `{"positionCode":"A-01-01-01","palletCode":"LE0001"}` |
| 空架解绑仓位 | `unbind-rack` | `{"positionCode":"A-01-01-01"}` |
| 托盘解绑空架 | `unbind-pallet` | `{"positionCode":"A-01-01-01","palletCode":"LE0001"}` |

> WCS 库位状态机：`FREE → HAS_RACK → HAS_RACK_GOODS`。绑定/解绑接口校验前置状态，失败返回 `success:false`，WES 记日志并告警。

---

## 7. 任务取消与查询

### 7.1 取消

- WES 现有 `doCancel` 调 `rcs-cancel-order-url`，改为调 `POST /api/wms/tasks/cancel {taskNo}`；
- WCS 取消可行性判定：未取货/全部 PENDING 才允许取消，否则返回：

```json
{ "success": false, "reason": "NOT_CANCELABLE", "message": "不允许取消: ..." }
```

- WES 处理：`success:true` → 指令置「5 取消」并联动；`reason=NOT_CANCELABLE` → 指令保持当前状态并提示；
- 取消成功会收到 `CANCELLED` 回调（与 RCS 时代一致），WES 需容忍「取消接口返回成功 + 稍后回调取消」两种到达路径（幂等处理）。

### 7.2 查询（可选）

WCS 有主动回调，WES 一般无需轮询查询。如需兜底，可仿现有 `queryOrderStatus` 增加「查询 WCS 任务状态」接口，按 `instr_num` 关联展示。

---

## 8. 编码映射规则

| 项 | WES | WCS | 规则 |
|---|---|---|---|
| 任务号 | `logistics_ins_task.instr_num` | `taskNo` | **相同值**，直接映射 |
| 库位码 | `bas_location.location_code`（或 `reflection_code01`） | `fromCode/toCode/positionCode` | **相同值**（已确认两边编码一致） |
| 托盘/容器码 | `logistics_le.le_code` | `palletCode` | 相同值 |
| 任务类型 | `IN/OUT/TRF/CNT/BACK/OUT_BACK/CALL/CNT_BACK` | `INBOUND/OUTBOUND/MOVE` | 按 §4.4 映射：`IN→INBOUND`、`OUT/CNT/CALL→OUTBOUND`、`TRF→MOVE`、`BACK/OUT_BACK/CNT_BACK→INBOUND` |
| 回调任务类型 | `instr_type` | `taskType(INBOUND/OUTBOUND/MOVE)` | 回传时按 §4.4 反向转换（`INBOUND→IN/CNT_BACK/BACK/OUT_BACK`、`OUTBOUND→OUT/CNT/CALL`、`MOVE→TRF`），回写指令类型一致性校验 |

> 若未来 WES 引入多仓库/多区域映射，在 §8 基础上扩展映射配置表即可，当前不做。

---

## 9. WES 侧改造清单（代码级）

### 9.1 新增文件

| 文件 | 说明 |
|---|---|
| `integrate/conifg/WcsApiConfig.java` | 仿 `RcsApiConfig`，`@ConfigurationProperties(prefix="wcs")`：`enabled/ip/port/taskInboundUrl/taskOutboundUrl/taskMoveUrl/taskCancelUrl/bindRackUrl/bindPalletUrl/unbindRackUrl/unbindPalletUrl/timeOut/notifyUrl` |
| `integrate/domain/conn/dto/WcsTaskDto.java` | `{taskNo, fromCode, toCode, maxHeight}` |
| `integrate/domain/conn/dto/WcsResultDto.java` | `{taskNo, status, taskType, fromCode, toCode}` |
| `integrate/domain/conn/dto/WcsTaskReturnDto.java` | 解析 WCS 响应：`{success, message, reason, toCode, poolSize}` |
| `integrate/domain/conn/dto/WcsPositionDto.java` | `{positionCode, palletCode}` |

### 9.2 修改文件

| 文件 | 改造点 |
|---|---|
| `integrate/enums/ApiConnEnum.java` | 新增：`WCS_MOVE_TASK("wcs_move_task","下发WCS搬运任务")`、`WCS_CANCEL_TASK("wcs_cancel_task","取消WCS任务")`、`WCS_UPDATE_SHELF_BOX_STATUS("wcs_update_shelf_box_status","修改仓位状态")`、`WCS_TASK_RESULT_BACK("wcs_task_result_back","WCS搬运任务结果回传")` |
| `conn/impl/ConnApiServiceImpl.java` | ① 新增 `genCreateWcsTask(LogisticsInsTask, BasLocation, BasLocation)`（构造 `WcsTaskDto`，写 `t_conn_api`：`from=SYS_WES, dest=SYS_WCS`）；② 新增 `doWcsTaskResultBack(WcsResultDto, LogisticsInsTask)`（§5.2 状态映射）；③ 新增 `sendWcsTaskByConnApiHandler`（调 `wcs.*` URL）；④ `doReset`/`doCancel` 适配 WCS 协议 |
| `conn/controller/ConnApiController.java` | 新增端点 `POST /conn/connApi/wcsTaskResultBack`（接收 WCS 回调，仿 `rcsTaskResultBack`） |
| `job/…/ConnApiJobService`（XXL-Job） | 新增 `sendWcsTaskByConnApiHandler` 处理器（或按 `dest_system` 分发到 WCS 发送器） |
| `integrate/service/common/IcommonService` 及实现 | `handleInsTaskResultBack` 的 `instr_type` 分派**无需改动**（WCS 只影响来源，不影响指令类型语义）；确认取消/完成处理对回调来源无耦合 |
| 入库分配 `InboundAllocationServiceImpl.doPutAway` | AGV 分支：`genCreateRcsTask` → `genCreateWcsTask` |
| 出库分配 `OutboundAllocationServiceImpl` | 同上 |
| 移库分配 `TransferAllocationServiceImpl` | 同上 |
| 盘点分配 `CountAllocationServiceImpl` | 同上 |
| `integrate/service/bas/BasLocationServiceImpl`（`updateRcsShelfBoxStatusUrl` 及触发点） | 库位绑定/解绑改调 WCS `positions/*` 四接口 |
| `application-dev.yml` / `application.yml` | 新增 `wcs:*` 配置段，`rcs.enabled=false` 或移除 `rcs` 段 |

### 9.3 复用不动的东西

- `t_conn_api` 表结构与异步下发机制、接口日志、失败重置（`doReset`）；
- XXL-Job 轮询框架与事件监听 `handleConnApiEvent`；
- `IcommonService.handleInsTaskResultBack` 库存/分配/容器联动（IN/OUT/TRF/CNT 处理器）；
- `BasLocation`、`LogisticsInsTask` 数据模型与编码规则。

---

## 10. 可靠性设计

| 保障项 | 机制 |
|---|---|
| 下发不丢失 | `t_conn_api` 落库 + XXL-Job 轮询 `async_status=create` 重发；失败可 `doReset` 手工重置 |
| 回写不丢失 | WCS 可靠回调 PENDING 表 + 指数退避重试 + ABANDONED 告警 |
| 回写幂等 | WES 端点按任务终态去重；WCS 按 `(task_no, task_status)` 唯一索引去重 |
| 乱序防护 | WES 端点沿用严格前序状态校验（1→2→3→终态） |
| 任务号冲突 | WCS 侧「任务号重复」校验，WES 捕获后置异常并告警 |
| 对账（可选增强） | 定期按 `instr_num` 拉取 WCS 任务状态与 WES 指令状态比对，输出不一致清单 |

---

## 11. 安全与鉴权

- WCS `/api/wms/*` 目前**无认证**（开发态）。生产接入前必须在 WCS 侧增加：
  - 方案 A：网关/IP 白名单 + 共享 Token 请求头校验（推荐）；
  - 方案 B：WES 侧按现有 RCS 风格在 URL 附加 token（`?token=xxx`），WCS 侧增加拦截器校验。
- WCS 回调端点建议同样做 IP 白名单/Token 校验，防止伪造回调驱动库存变更。

---

## 12. 配置项示例（WES 侧）

```yaml
wcs:
  enabled: true
  ip: 192.168.1.85
  port: 8080
  task-inbound-url: /api/wms/tasks/inbound
  task-outbound-url: /api/wms/tasks/outbound
  task-move-url: /api/wms/tasks/move
  task-cancel-url: /api/wms/tasks/cancel
  bind-rack-url: /api/wms/positions/bind-rack
  bind-pallet-url: /api/wms/positions/bind-pallet
  unbind-rack-url: /api/wms/positions/unbind-rack
  unbind-pallet-url: /api/wms/positions/unbind-pallet
  time-out: 3000
  notify-url: http://<wes-ip>:<wes-port>/conn/connApi/wcsTaskResultBack
```

WCS 侧（已具备，仅需配置真实 WES 地址）：

```yaml
wms:
  callback:
    enabled: true
    url: http://<wes-ip>:<wes-port>/conn/connApi/wcsTaskResultBack
    time-out: 3000
    max-retries: 5
    retry-backoff-sec: "30,60,120,300,600"
```

---

## 13. 测试与验收

### 13.1 单元测试（WES）

- `doWcsTaskResultBack` 状态映射（5 种 WCS 状态 → 0-7）；
- 乱序回调拒绝、重复回调幂等；
- 下发报文构造（WES 8 类指令 → 按 §4.4 映射到对应 WCS URL 与字段：IN/CNT_BACK/BACK/OUT_BACK→inbound、OUT/CNT/CALL→outbound、TRF→move）。

### 13.2 联调验收用例

| # | 场景 | 预期 |
|---|---|---|
| 1 | 入库单分配 → 下发 | WCS 收到 `INBOUND`，WES 指令 1 已接收 |
| 2 | WCS 完成搬运 | 回调 `DONE`，WES 指令 4 完成，库存/容器联动正确 |
| 3 | 出库缓存区满 | WES 收到 `OUTBOUND_BUFFER_FULL`，指令 6 异常，重试后成功 |
| 4 | 蓄单池入库 | WES 收到「已入蓄单池」，出池执行后回调推进至完成 |
| 5 | 取消未取货任务 | WCS 返回成功 + `CANCELLED` 回调，WES 指令 5 取消且库存回滚 |
| 6 | 取消已取货任务 | WCS 返回 `NOT_CANCELABLE`，WES 指令保持 |
| 7 | 库位绑定/解绑 | WCS 仓位状态同步，绑定失败有日志告警 |
| 8 | WCS 宕机后恢复 | 下发任务由 XXL-Job 补发；回调由 WCS 重试补推 |
| 9 | RCS 通道下线 | `rcs.enabled=false` 后无任何 RCS 调用残留 |

---

## 14. 实施计划

| 阶段 | 内容 | 预估 |
|---|---|---|
| 1. 配置与 DTO | WcsApiConfig + 4 个 DTO + ApiConnEnum 扩展 | 0.5 天 |
| 2. 下发通道 | `genCreateWcsTask` + XXL-Job 发送处理器 + 4 个分配服务改造 | 1.5 天 |
| 3. 回调通道 | `doWcsTaskResultBack` + `wcsTaskResultBack` 端点 + 幂等/乱序 | 1 天 |
| 4. 库位同步 | 4 个 positions 接口调用改造 | 0.5 天 |
| 5. 取消/异常/配置 | `doCancel` 改造 + 异常场景处理 + yml 配置 | 0.5 天 |
| 6. 测试与联调 | 单测 + 联调验收用例 + RCS 下线验证 | 1.5 天 |

**合计约 5.5 人日**（不含 WCS 侧鉴权加固，约 0.5 人日）。

---

## 附：关键代码依据

- WCS 接口：`wcs-app/.../controller/WmsController.java`、`wcs-accumulation-pool/.../service/task/TaskCommandService.java`
- WCS 可靠回调：`wcs-reliable-callback/.../callback/ReliableCallbackService.java`、`wcs-app/.../service/wms/WmsCallbackService.java`
- WES 对接骨架：`wes-modules-conn/.../impl/ConnApiServiceImpl.java`、`conn/controller/ConnApiController.java`
- WES 配置：`integrate/conifg/RcsApiConfig.java`、`wes-server/src/main/resources/application-dev.yml`
- WES 常量：`integrate/constant/LogisticsConst.java`、`integrate/enums/ApiConnEnum.java`
