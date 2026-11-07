package com.warehouse.wcs.service.orchestration.spi;

/**
 * 出库目标位选位 SPI（项目定制插件插槽）。
 *
 * <p>不同项目有不同的选位需求：实现本接口并注册为 Spring Bean 即可改变出库目标位的
 * 自动分配规则，核心编排代码零改动。由 {@code OutboundTargetAllocator} 在内置默认逻辑
 * 之前按 {@link #priority()} 升序依次尝试，首个返回非 null 即终局。</p>
 *
 * <p>契约：</p>
 * <ul>
 *   <li>返回 null = 本插件放弃，轮到下一个插件（最终回退内置默认逻辑：直运预留区优先 / 编码升序）</li>
 *   <li>返回库位编码 = 候选目标位；调用方会按 {@code targetState} 执行 CAS 锁定，
 *       锁定失败（状态不符或已被占）视为放弃并继续下一插件</li>
 *   <li>插件也可以自行通过 {@code PositionService.findAndLock*} 锁定后返回编码——
 *       同任务重复锁定是幂等可重入的</li>
 *   <li>插件应选择允许目标区域内的库位（参考 ctx.targetZone() 与流向规则 targetZones）</li>
 *   <li>插件抛异常会被捕获并跳过，不影响兜底逻辑</li>
 * </ul>
 *
 * <p>示例（重托盘优先去大库位区）：</p>
 * <pre>{@code
 * @Component
 * public class HeavyPalletFirstAllocator implements TargetAllocatorSpi {
 *     @Override public String name() { return "HeavyPalletFirst"; }
 *     @Override public int priority() { return 10; }   // 越小越先尝试
 *     @Override
 *     public String allocate(TargetAllocationContext ctx) {
 *         // 资源不满足返回 null 走默认逻辑；选中返回库位编码
 *         return null;
 *     }
 * }
 * }</pre>
 */
public interface TargetAllocatorSpi {

    /** 插件名（日志与排障标识） */
    String name();

    /** 优先级，数值越小越先尝试（默认 100） */
    default int priority() {
        return 100;
    }

    /**
     * 尝试为出库任务选择目标缓存位。
     *
     * @param ctx 选位上下文（源位/巷道/直运标记/规则目标区/期望状态）
     * @return 候选库位编码（由调用方锁定）；null = 放弃，走下一个插件或内置默认逻辑
     */
    String allocate(TargetAllocationContext ctx);
}
