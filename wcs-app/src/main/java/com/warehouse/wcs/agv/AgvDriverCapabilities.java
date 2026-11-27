package com.warehouse.wcs.agv;

import com.warehouse.wcs.dto.RcsPermissionResult;
import com.warehouse.wcs.spi.AgvDriver;
import com.warehouse.wcs.spi.RcsInstance;
import org.springframework.aop.framework.AopProxyUtils;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AGV 驱动「适配器能力矩阵」：{@link AgvDriver} 的多厂商扩展点目录 + 覆写情况探针。
 *
 * <p>要解决的问题：{@link AgvDriver} 的每个多厂商扩展点都带<b>默认实现</b>（默认即内置 legacy
 * 协议语义）。新厂商驱动只实现「必选三件套」也能编译通过、也能启动，但下发给对方的是 legacy
 * 字段名、按 legacy 口径判成功——错在协议层却看不出错，现场表现为"任务下发成功但车不动"
 * "回调来了但任务不完成"。</p>
 *
 * <p>本类把「哪些扩展点没被该厂商覆写」变成可枚举、可展示的事实：
 * 「RCS 配置 → 能力矩阵」按 适配器 × 扩展点 排版，高风险未覆写项醒目标出。</p>
 *
 * <h3>判定方式</h3>
 * <p>纯反射：沿实现类的继承链找同名同参的 {@code getDeclaredMethod}，命中且<b>非 abstract</b>
 * 即视为该适配器自行实现。因此：</p>
 * <ul>
 *   <li>{@code LegacyRcsAdapter} 覆写「按实例下发/取消/启用、暂停/恢复接收」→ 这几项显示自实现；</li>
 *   <li>其余未覆写项显示「继承默认」——内置 legacy 用默认实现就是它自己的协议，故
 *       {@code builtin=true} 的行不产生任何隐患标记；</li>
 *   <li>隐藏扩展点在抽象基类里实现时同样算已覆写（继承链上第一个非 abstract 声明即为准）。</li>
 * </ul>
 *
 * @see RcsDriverDispatcher#describe()
 */
public final class AgvDriverCapabilities {

    private AgvDriverCapabilities() {
    }

    // ────────────────────────── 风险等级 ──────────────────────────

    /** 厂商语义必然不同：继承默认实现 = 按 legacy 协议与厂商通信，属于必错，只是错得安静 */
    public static final String RISK_HIGH = "HIGH";
    /** 默认实现是「空操作 + 返回成功」：厂商确实需要该动作时，继承会让调用方以为已生效 */
    public static final String RISK_MID = "MID";
    /** 默认实现是合理的委托/等价行为：单实例、无此语义的适配器继承属正常 */
    public static final String RISK_LOW = "LOW";

    // ────────────────────────── 分组标题 ──────────────────────────

    public static final String GROUP_OUTBOUND = "出站报文";
    public static final String GROUP_INBOUND = "入站解析";
    public static final String GROUP_MULTI = "多实例透传";
    public static final String GROUP_EXTRA = "补充动作";

    /**
     * 一个多厂商扩展点（{@link AgvDriver} 上一个带默认实现的方法）。
     *
     * <p>不含 {@code dispatchTask(String)} / {@code cancelTask(String)} / {@code isEnabled()} 与
     * {@code adapter()}：前者由编译器强制实现（必然"已覆写"，列出来是全 ✔ 的噪音），
     * 后者是分发键本身而非能力。</p>
     *
     * @param key    方法名（前端列 key）
     * @param label  中文短名
     * @param group  分组标题（同组在表头合并）
     * @param risk   风险等级，见 {@link #RISK_HIGH} 等
     * @param hint   继承默认实现会导致什么后果
     * @param params 形参类型（反射用）
     */
    public record ExtensionPoint(String key, String label, String group, String risk, String hint,
                                 Class<?>[] params) {
    }

    /** 扩展点全量目录（顺序即前端列顺序，分组内连续） */
    private static final List<ExtensionPoint> CATALOG = List.of(
            new ExtensionPoint("buildDispatchRequest", "出站报文组装", GROUP_OUTBOUND, RISK_HIGH,
                    "legacy 把车辆编号写进 robotId；厂商字段名不同（agvCode/vehicleNo）或需外层包裹、签名时，"
                            + "继承默认会让对方收不到车辆标识",
                    new Class<?>[]{RcsInstance.class, String.class, String.class}),
            new ExtensionPoint("checkDispatchResponse", "出站响应判定", GROUP_OUTBOUND, RISK_HIGH,
                    "legacy 只认 code 缺省或为 0；厂商用 success/errcode/HTTP 状态码/纯文本应答时，"
                            + "继承默认会把成功判成失败（或反过来静默放行）",
                    new Class<?>[]{RcsInstance.class, String.class}),
            new ExtensionPoint("parseCallback", "任务状态回调解析", GROUP_INBOUND, RISK_HIGH,
                    "legacy 读 batchNumber/status/loadCompleted；继承默认会解析不出厂商回调的字段",
                    new Class<?>[]{RcsInstance.class, String.class}),
            new ExtensionPoint("parsePermission", "权限申请解析", GROUP_INBOUND, RISK_HIGH,
                    "legacy 读 batchNumber/taskType；继承默认会在厂商申请取/卸货权限时报文非法",
                    new Class<?>[]{RcsInstance.class, String.class}),
            new ExtensionPoint("formatPermissionResponse", "权限应答格式化", GROUP_INBOUND, RISK_HIGH,
                    "legacy 直接序列化规范化响应；继承默认时厂商可能识别不了应答而当作拒绝",
                    new Class<?>[]{RcsInstance.class, RcsPermissionResult.class}),
            new ExtensionPoint("dispatchTask", "按实例下发", GROUP_MULTI, RISK_LOW,
                    "默认忽略实例、委托到无实例重载——单实例适配器继承属正常",
                    new Class<?>[]{RcsInstance.class, String.class}),
            new ExtensionPoint("cancelTask", "按实例取消", GROUP_MULTI, RISK_LOW,
                    "默认忽略实例、委托到无实例重载——单实例适配器继承属正常",
                    new Class<?>[]{RcsInstance.class, String.class}),
            new ExtensionPoint("isEnabled", "按实例启用判定", GROUP_MULTI, RISK_LOW,
                    "默认忽略实例、委托到无实例重载——单实例适配器继承属正常",
                    new Class<?>[]{RcsInstance.class}),
            new ExtensionPoint("pauseReceiveTask", "暂停接收任务", GROUP_EXTRA, RISK_MID,
                    "默认空操作并返回 true；厂商确实需要暂停控制时，继承默认会让调用方以为已暂停"
                            + "（该车仍被 RCS 派发后台任务）",
                    new Class<?>[]{RcsInstance.class, String.class}),
            new ExtensionPoint("resumeReceiveTask", "恢复接收任务", GROUP_EXTRA, RISK_MID,
                    "默认空操作并返回 true；厂商确实需要接收控制时，继承默认会让该车长期处于"
                            + "「暂停接收」而不再被派单",
                    new Class<?>[]{RcsInstance.class, String.class})
    );

    /** 扩展点目录（只读，顺序即前端列顺序） */
    public static List<ExtensionPoint> catalog() {
        return CATALOG;
    }

    /**
     * 探测某驱动实例的扩展点覆写情况。
     *
     * @param driverBean 驱动实例（可为 Spring AOP 代理，内部会解包到目标类）
     * @param builtin    是否内置 legacy 适配器：对内它就是协议基准，继承默认不算隐患
     * @return 两个 key：{@code capabilities}（每格 {@code {key,label,group,risk,hint,overridden}}）、
     *         {@code silentLegacyRisks}（非内置适配器上「高风险且未覆写」的方法名清单，会静默套用 legacy 语义）
     */
    public static Map<String, Object> inspect(Object driverBean, boolean builtin) {
        Class<?> impl = targetClass(driverBean);
        List<Map<String, Object>> capabilities = new ArrayList<>(CATALOG.size());
        List<String> silentLegacyRisks = new ArrayList<>();

        for (ExtensionPoint point : CATALOG) {
            boolean overridden = overridden(impl, point.params(), point.key());

            Map<String, Object> cap = new LinkedHashMap<>();
            cap.put("key", point.key());
            cap.put("label", point.label());
            cap.put("group", point.group());
            cap.put("risk", point.risk());
            cap.put("hint", point.hint());
            cap.put("overridden", overridden);
            capabilities.add(cap);

            // 内置 legacy 用默认实现 = 用本协议：只有「非内置适配器」继承默认才叫隐患
            if (!builtin && !overridden && RISK_HIGH.equals(point.risk())) {
                silentLegacyRisks.add(point.key());
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("capabilities", capabilities);
        result.put("silentLegacyRisks", silentLegacyRisks);
        return result;
    }

    /**
     * 实现类是否自行实现了该方法。
     *
     * <p>沿继承链自下而上找 {@code getDeclaredMethod}：命中且非 abstract 即算已实现
     * （抽象中间类把方法重新声明为 abstract 不算实现，继续向上找）。</p>
     *
     * @param impl   实现类；{@code null} 视为未实现
     * @param params 形参类型
     * @param name   方法名
     */
    public static boolean overridden(Class<?> impl, Class<?>[] params, String name) {
        Class<?> current = impl;
        while (current != null && current != Object.class) {
            Method method;
            try {
                method = current.getDeclaredMethod(name, params);
            } catch (NoSuchMethodException e) {
                current = current.getSuperclass();
                continue;
            }
            if (!Modifier.isAbstract(method.getModifiers()) && !Modifier.isStatic(method.getModifiers())) {
                return true;
            }
            current = current.getSuperclass();
        }
        return false;
    }

    /** 解包 Spring AOP 代理（CGLIB / JDK 动态代理）到目标类，避免把代理类的转发方法误判成"厂商自实现" */
    private static Class<?> targetClass(Object bean) {
        if (bean == null) {
            return null;
        }
        try {
            return AopProxyUtils.ultimateTargetClass(bean);
        } catch (RuntimeException e) {
            return bean.getClass();
        }
    }
}
