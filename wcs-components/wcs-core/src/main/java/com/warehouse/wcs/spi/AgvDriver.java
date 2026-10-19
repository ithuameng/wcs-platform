package com.warehouse.wcs.spi;

/**
 * AGV 通信驱动 SPI 接口
 * <p>
 * 定义 AGV/RCS 任务下发和取消的标准接口。
 * 实现类通过 Spring Bean 注入到 StepExecutor，由 Profile 条件决定使用哪个实现。
 *
 * <h3>实现体系</h3>
 * <ul>
 *   <li>{@code HttpAgvDriver} — 生产环境：通过 HTTP 对接真实 RCS 系统</li>
 *   <li>{@code VirtualAgvDriver} — 仿真环境：内存状态机模拟 AGV 行为，自动回调节奏</li>
 * </ul>
 *
 * <h3>约定</h3>
 * <ul>
 *   <li>dispatchTask 调用后，AGV 应异步通过 /rcsTaskResultBack 回调通知结果</li>
 *   <li>cancelTask 应同步返回取消结果</li>
 *   <li>requestData 为完整的 JSON 请求体（含 batchNumber、robotId 等）</li>
 * </ul>
 */
public interface AgvDriver {

    /**
     * 下发任务到 AGV/RCS 系统。
     *
     * @param requestData 任务请求 JSON（含 batchNumber, sourceCode, targetCode, robotId 等）
     * @return RCS 响应文本（成功为空或成功消息，失败抛异常）
     * @throws RuntimeException 下发失败时抛出
     */
    String dispatchTask(String requestData);

    /**
     * 取消正在执行的 AGV 任务。
     *
     * @param batchNumber 任务批次号（对应 stepId/agvCommandId）
     * @return true=取消成功, false=RCS 拒绝取消
     */
    boolean cancelTask(String batchNumber);

    /**
     * 当前驱动是否启用（用于 StepExecutor 判断是否跳过 HTTP 调用）。
     *
     * @return true=驱动可用
     */
    boolean isEnabled();
}
