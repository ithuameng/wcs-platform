package com.warehouse.wcs.spi;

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
}
