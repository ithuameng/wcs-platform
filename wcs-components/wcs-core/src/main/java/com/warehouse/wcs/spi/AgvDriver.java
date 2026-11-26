package com.warehouse.wcs.spi;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.dto.RcsCallbackEvent;
import com.warehouse.wcs.dto.RcsPermissionRequest;
import com.warehouse.wcs.dto.RcsPermissionResult;

/**
 * AGV 通信驱动 SPI 接口
 * <p>
 * 定义 AGV/RCS 任务下发和取消的标准接口。
 * 实现类通过 Spring Bean 注入到 StepExecutor，由 Profile 条件决定使用哪个实现。
 *
 * <h3>实现体系</h3>
 * <ul>
 *   <li>{@code LegacyRcsAdapter} — 生产环境：通过 HTTP 对接真实 RCS 系统（内置老协议，adapter=legacy）</li>
 *   <li>{@code VirtualAgvDriver} — 仿真环境：内存状态机模拟 AGV 行为，自动回调节奏（adapter=legacy）</li>
 * </ul>
 *
 * <h3>多 RCS / 多厂商支持</h3>
 * <p>带 {@link RcsInstance} 参数的重载为多实例扩展点：调用方按 step 品类路由出目标实例后传入，
 * 适配器据此选择地址/协议。单实例（存量）场景由默认方法委托到无实例版本，行为逐比特不变。</p>
 *
 * <p><b>接入新厂商（如穿梭车 RCS）</b>：新增一个 {@code AgvDriver} 实现，用 {@link #adapter()}
 * 声明自己的协议标识，再在「RCS 配置」页把实例的 {@code adapter} 指向该标识即可——分发由
 * {@code RcsDriverDispatcher} 按 {@link RcsInstance#getAdapter()} 自动完成，调用方无需改动。
 * 协议标识重复时以先注册者为准并告警；标识无对应实现时回落 {@code legacy} 驱动并记错误日志。</p>
 *
 * <h3>约定</h3>
 * <ul>
 *   <li>dispatchTask 调用后，AGV 应异步通过回调通知结果（默认 /rcsTaskResultBack）</li>
 *   <li>cancelTask 应同步返回取消结果</li>
 *   <li>requestData 为完整的 JSON 请求体（含 batchNumber、robotId 等）</li>
 * </ul>
 */
public interface AgvDriver {

    /**
     * 适配器协议标识（多厂商分发键，大小写不敏感）。
     *
     * <p>与「RCS 配置」页实例的 {@code adapter} 字段配对：实例声明哪个标识，
     * 任务就交给哪个 {@link AgvDriver} 实现下发。默认 {@code "legacy"}（内置 HTTP 老协议）。</p>
     *
     * @return 协议标识，如 {@code legacy} / {@code shuttle-x}
     */
    default String adapter() {
        return "legacy";
    }

    /**
     * 下发任务到 AGV/RCS 系统。
     *
     * @param requestData 任务请求 JSON（含 batchNumber, sourceCode, targetCode, robotId 等）
     * @return RCS 响应文本（成功为空或成功消息，失败抛异常）
     * @throws RuntimeException 下发失败时抛出
     */
    String dispatchTask(String requestData);

    /**
     * 下发任务到指定 RCS 实例（多 RCS 扩展点）。
     *
     * <p>默认实现忽略实例、委托到 {@link #dispatchTask(String)}——单实例适配器无需覆写。
     * 多实例适配器（如 {@code LegacyRcsAdapter}）应覆写以按 {@link RcsInstance} 的地址/协议下发。</p>
     *
     * @param target 目标 RCS 实例；{@code null} 表示使用默认实例
     */
    default String dispatchTask(RcsInstance target, String requestData) {
        return dispatchTask(requestData);
    }

    /**
     * 取消正在执行的 AGV 任务。
     *
     * @param batchNumber 任务批次号（对应 stepId/agvCommandId）
     * @return true=取消成功, false=RCS 拒绝取消
     */
    boolean cancelTask(String batchNumber);

    /**
     * 取消指定 RCS 实例上的任务（多 RCS 扩展点）。
     *
     * <p>默认实现忽略实例、委托到 {@link #cancelTask(String)}。</p>
     *
     * @param target 目标 RCS 实例；{@code null} 表示使用默认实例
     */
    default boolean cancelTask(RcsInstance target, String batchNumber) {
        return cancelTask(batchNumber);
    }

    /**
     * 当前驱动是否启用（用于 StepExecutor 判断是否跳过 HTTP 调用）。
     *
     * @return true=驱动可用
     */
    boolean isEnabled();

    /**
     * 指定 RCS 实例是否启用（多 RCS 扩展点）。
     *
     * <p>默认实现忽略实例、委托到 {@link #isEnabled()}。</p>
     *
     * @param target 目标 RCS 实例；{@code null} 表示使用默认实例
     */
    default boolean isEnabled(RcsInstance target) {
        return isEnabled();
    }

    // ==================== 入站回调解析（多厂商） ====================
    // 入站端点固定为 /rcs/callback/{instanceKey}、/rcs/permission/{instanceKey}，
    // 由 instanceKey 定位实例后交给对应驱动解析——各厂商字段/语义差异收敛在驱动内部。

    /**
     * 解析入站「任务状态回传」报文为规范化事件（多厂商扩展点）。
     *
     * <p>默认按内置 legacy 协议解析（{@code batchNumber / status / loadCompleted}）。</p>
     *
     * @param target  目标 RCS 实例；{@code null} 表示默认实例
     * @param rawBody 原始回调报文
     * @return 规范化事件
     * @throws RuntimeException 报文非法时抛出（调用方据此返回失败）
     */
    default RcsCallbackEvent parseCallback(RcsInstance target, String rawBody) {
        return RcsCallbackEvent.fromLegacy(rawBody);
    }

    /**
     * 解析入站「取/卸货权限申请」报文为规范化请求（多厂商扩展点）。
     *
     * <p>默认按内置 legacy 协议解析（{@code batchNumber / taskType}）。</p>
     *
     * @param target  目标 RCS 实例；{@code null} 表示默认实例
     * @param rawBody 原始权限申请报文
     * @return 规范化请求
     * @throws RuntimeException 报文非法时抛出
     */
    default RcsPermissionRequest parsePermission(RcsInstance target, String rawBody) {
        return RcsPermissionRequest.fromLegacy(rawBody);
    }

    /**
     * 将规范化的权限响应格式化为厂商期望的响应报文（多厂商扩展点）。
     *
     * <p>默认直接序列化规范化响应（与内置 legacy 协议一致）。</p>
     *
     * @param target 目标 RCS 实例；{@code null} 表示默认实例
     * @param result WCS 业务判定结果
     * @return 厂商期望的响应报文（JSON 文本）
     */
    default String formatPermissionResponse(RcsInstance target, RcsPermissionResult result) {
        return result == null ? null : result.toJson();
    }

    // ==================== 出站请求组装 / 响应判定（多厂商） ====================

    /**
     * 把 WCS 规范任务报文组装为该厂商的出站下发报文（多厂商扩展点）。
     *
     * <p>内置 legacy 协议把车辆编号写入 {@code robotId} 字段；厂商字段名不同
     * （{@code agvCode} / {@code vehicleNo} 等）或需要额外包裹、签名时由该厂商驱动覆写。</p>
     *
     * <p>调用时机：步骤下发前由 {@code DispatchHandler} 调用一次，返回值同时写回 step 持久化。
     * {@code robotId} 为空表示 RCS 自主选车，默认实现原样返回。</p>
     *
     * @param target      目标 RCS 实例；{@code null} 表示默认实例
     * @param requestData WCS 规范下发报文
     * @param robotId     AGV 编号；为空表示不指定车辆
     * @return 厂商期望的出站请求报文
     */
    default String buildDispatchRequest(RcsInstance target, String requestData, String robotId) {
        return legacyBuildDispatchRequest(requestData, robotId);
    }

    /**
     * 判定「下发任务」出站响应是否成功（多厂商扩展点）。
     *
     * <p>内置 legacy 协议：响应须为可解析 JSON 且 {@code code} 缺省或为 0，否则判失败。
     * 厂商用 {@code success} / {@code errcode} / HTTP 状态码 / 纯文本应答时覆写本方法。</p>
     *
     * <p>调用方（{@code DispatchHandler} / 补偿下发）据此把步骤判失败，方法内不抛异常。</p>
     *
     * @param target      目标 RCS 实例；{@code null} 表示默认实例
     * @param rawResponse RCS 返回的原始响应文本
     * @return {@code null}=成功；非空=失败原因
     */
    default String checkDispatchResponse(RcsInstance target, String rawResponse) {
        return legacyCheckDispatchResponse(rawResponse);
    }

    /**
     * 内置 legacy 协议的出站报文组装（默认实现与「无驱动」兜底共用）。
     *
     * @apiNote 非 SPI 契约，厂商驱动无需调用
     */
    static String legacyBuildDispatchRequest(String requestData, String robotId) {
        if (robotId == null || robotId.isEmpty()) {
            return requestData;
        }
        try {
            JSONObject obj = JSONUtil.parseObj(requestData);
            obj.set("robotId", robotId);
            return obj.toString();
        } catch (Exception e) {
            // 报文非 JSON 时保持原文（与存量行为一致）
            return requestData;
        }
    }

    /**
     * 内置 legacy 协议的出站响应判定（默认实现与「无驱动」兜底共用）。
     *
     * @apiNote 非 SPI 契约，厂商驱动无需调用
     */
    static String legacyCheckDispatchResponse(String rawResponse) {
        try {
            JSONObject resp = JSONUtil.parseObj(rawResponse);
            Integer code = resp.getInt("code");
            if (code != null && code != 0) {
                return resp.getStr("msg", "AGV返回异常");
            }
            return null;
        } catch (Exception e) {
            return "AGV响应无法解析: " + e.getMessage();
        }
    }

    // ==================== 出站补充动作（多厂商） ====================

    /**
     * 恢复接收任务：解除该车的「暂停接收」状态，交还 RCS 后台调度（充电/回库等）。
     *
     * <p>本次下发前解除上一次下发后设置的暂停；中止/任务完成后同样需要调用，否则该车
     * 将永远不被 RCS 再次派发。默认无操作返回 {@code true}，仅按需厂商覆写。</p>
     *
     * @param target  目标 RCS 实例；{@code null} 表示默认实例
     * @param robotId AGV 编号；为空表示不针对具体车（调用方可跳过）
     * @return true=调用成功或无需调用
     */
    default boolean resumeReceiveTask(RcsInstance target, String robotId) {
        return true;
    }

    /**
     * 暂停接收任务：下发成功后阻止 RCS 对该车触发后台任务，由 WCS 独占控制。
     *
     * <p>默认无操作返回 {@code true}，仅按需厂商覆写。</p>
     *
     * @param target  目标 RCS 实例；{@code null} 表示默认实例
     * @param robotId AGV 编号；为空表示不针对具体车（调用方可跳过）
     * @return true=调用成功或无需调用
     */
    default boolean pauseReceiveTask(RcsInstance target, String robotId) {
        return true;
    }
}
