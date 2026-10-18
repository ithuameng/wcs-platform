package com.warehouse.wcs.strategy.sdk;

import java.lang.annotation.*;

/**
 * 策略元数据注解。
 *
 * <p>标注在 {@code OrchestrationStrategy} 实现类上，用于声明策略在注册表中的显示信息。
 * 第三方策略开发者需在实现类上添加此注解，以便 {@link StrategyPackRegistrar} 自动发现。
 *
 * <pre>{@code
 *  @StrategyMetadata(
 *      name = "MyCustomInbound",
 *      displayName = "自定义入库策略",
 *      description = "基于重量分派不同AGV",
 *      group = "customer",
 *      priority = 200
 *  )
 *  public class MyCustomInboundStrategy implements OrchestrationStrategy { ... }
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Documented
public @interface StrategyMetadata {

    /**
     * 策略唯一名称（注册表 key）。
     * 如果不指定，将回退到类的 simpleName。
     */
    String name() default "";

    /**
     * 策略显示名称（前端展示用）
     */
    String displayName() default "";

    /**
     * 策略描述
     */
    String description() default "";

    /**
     * 策略分组：
     * <ul>
     *   <li>{@code builtin} — 内置策略</li>
     *   <li>{@code customer} — 第三方自定义策略</li>
     * </ul>
     */
    String group() default "builtin";

    /**
     * 注册优先级，数值越小越靠前（默认100）。
     * 同名冲突时，优先级高的覆盖优先级低的。
     */
    int priority() default 100;
}
