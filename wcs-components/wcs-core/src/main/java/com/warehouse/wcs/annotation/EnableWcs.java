package com.warehouse.wcs.annotation;

import org.springframework.context.annotation.Import;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 一键启用 WCS 框架。
 * <p>标注在宿主应用启动类上，即可聚合激活全部 WCS 子框架：
 * <ul>
 *   <li>核心编排（wcs-orchestration）：{@code TaskOrchestrator} / {@code StepExecutor} / {@code TaskPlanStore} / {@code OrchestrationService}</li>
 *   <li>多 AGV 任务队列（wcs-robot-task-queue）：{@code AgvTaskQueue} / {@code AgvFleetConfig}</li>
 *   <li>库位资源锁（wcs-resource-lock）：{@code PositionService}（CAS 库位锁）</li>
 *   <li>任务流规则引擎（wcs-rule-engine）：{@code SceneRouter} / {@code StrategyChainFactory}</li>
 *   <li>蓄单池（wcs-accumulation-pool）：{@code OrderPoolService} / {@code AccumulationTimer}</li>
 *   <li>可靠回调（wcs-reliable-callback）：{@code ReliableCallbackService}（重试调度需宿主开启 @EnableScheduling）</li>
 *   <li>PLC 工业接入（wcs-plc-starter，默认关闭）：S7 / Modbus 驱动</li>
 * </ul>
 * <p>特性：
 * <ul>
 *   <li><b>引入即用</b>：所有含组件的子框架均已注册 spring.factories（wcs-orchestration / wcs-robot-task-queue /
 *       蓄单池 / 资源锁 / 可靠回调 / 规则引擎 / PLC），引入依赖即自动激活，本注解不改变该行为。</li>
 *   <li><b>聚合声明</b>：作为框架的显式依赖声明与聚合入口，便于使用者确认 WCS 能力边界；导入与
 *       spring.factories 加载的配置类相同，Spring 自动去重不会重复注册。</li>
 *   <li><b>classpath 容错</b>：宿主未引入某子框架依赖时自动跳过，不影响启动。</li>
 *   <li><b>开关语义</b>：注解属性仅对未注册 spring.factories 的模块严格生效（当前仅 PLC 的默认关闭语义由
 *       {@code wcs.plc.enabled} 配置主导）；已注册模块的启停由依赖引入决定。</li>
 * </ul>
 * <p>示例：
 * <pre>{@code
 * @SpringBootApplication
 * @EnableWcs
 * public class MyApp { ... }
 * }</pre>
 *
 * @author WCS Platform
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@Import(WcsImportSelector.class)
public @interface EnableWcs {

    /**
     * 是否启用核心编排（wcs-orchestration）。
     * <p>提供任务编排、步骤执行、计划存储、编排追踪等核心能力，默认开启。
     */
    boolean orchestration() default true;

    /**
     * 是否启用多 AGV 任务队列（wcs-robot-task-queue），默认开启。
     */
    boolean robotTaskQueue() default true;

    /**
     * 是否启用库位资源锁（wcs-resource-lock），默认开启。
     */
    boolean resourceLock() default true;

    /**
     * 是否启用任务流规则引擎（wcs-rule-engine），默认开启。
     */
    boolean ruleEngine() default true;

    /**
     * 是否启用蓄单池（wcs-accumulation-pool），默认开启。
     */
    boolean accumulationPool() default true;

    /**
     * 是否启用可靠回调（wcs-reliable-callback），默认开启。
     */
    boolean reliableCallback() default true;

    /**
     * 是否启用 PLC 工业接入（wcs-plc-starter），默认关闭。
     * <p>工业现场（S7 / Modbus）为可选能力，框架层面默认不主动导入；
     * 若宿主已引入 wcs-plc-starter 依赖且配置 {@code wcs.plc.enabled=true}，PLC 组件仍可通过其自动配置生效。
     */
    boolean plc() default false;
}
