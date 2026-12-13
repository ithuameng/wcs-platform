package com.warehouse.wcs.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * WCS 内核统一启用入口（聚合标记）。
 *
 * <p>标注在宿主应用启动类上，声明"本应用以内核为底座"。各子模块的实际装配
 * 全部由各自 {@code META-INF/spring/...AutoConfiguration.imports} 完成，
 * 引入依赖即生效，本注解不参与 Bean 注册——因此它<b>没有</b>模块级布尔属性，
 * 免得出现"注解写了 false、Bean 却照样加载"的假开关。</p>
 *
 * <p>能力清单与开关（关闭即整个模块不注册 Bean）：</p>
 * <table border="1">
 *   <caption>模块与开关</caption>
 *   <tr><th>能力</th><th>关键组件</th><th>开关（默认开启）</th></tr>
 *   <tr><td>核心编排</td><td>TaskOrchestrator / StepExecutor / TaskEntryService</td>
 *       <td>{@code wcs.kernel.orchestration.enabled}</td></tr>
 *   <tr><td>多 AGV 任务队列</td><td>AgvTaskQueue</td>
 *       <td>{@code wcs.kernel.robot-task-queue.enabled}</td></tr>
 *   <tr><td>库位资源锁</td><td>PositionPort / UnownedLockChecker</td>
 *       <td>{@code wcs.kernel.resource-lock.enabled}</td></tr>
 *   <tr><td>任务流规则引擎</td><td>SceneRouter / StrategyChainFactory</td>
 *       <td>{@code wcs.kernel.rule-engine.enabled}</td></tr>
 *   <tr><td>蓄单池</td><td>OrderPoolOrchestrator / AccumulationTimer</td>
 *       <td>{@code wcs.kernel.accumulation-pool.enabled}</td></tr>
 *   <tr><td>可靠回调</td><td>ReliableCallbackService</td>
 *       <td>{@code wcs.kernel.reliable-callback.enabled}</td></tr>
 *   <tr><td>JDBC 适配</td><td>Mapper / 仓储 / 端口实现</td>
 *       <td>{@code wcs.kernel.jdbc.enabled}</td></tr>
 *   <tr><td>PLC 工业接入</td><td>S7 / Modbus 驱动</td>
 *       <td>{@code wcs.plc.enabled}（默认<b>关闭</b>）</td></tr>
 * </table>
 *
 * <p>特性：</p>
 * <ul>
 *   <li><b>引入即用</b>：依赖在 classpath 上即自动装配，宿主无需 {@code @ComponentScan}；</li>
 *   <li><b>classpath 容错</b>：未引入的模块不会被加载，不影响启动；</li>
 *   <li><b>可替换</b>：关掉某个模块开关后，宿主提供同名端口的 Bean 即可替换实现，无需排除依赖。</li>
 * </ul>
 *
 * <p>示例：</p>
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
public @interface EnableWcs {
}
