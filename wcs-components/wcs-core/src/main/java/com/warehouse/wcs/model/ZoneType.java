package com.warehouse.wcs.model;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * 库位区域类型枚举
 *
 * 替代原先散落在各处的硬编码 String（"BUFFER"/"DOCK"/"STORAGE"），
 * 并将"该区域允许哪些位置状态"作为枚举属性内聚，实现 zone-aware 校验。
 *
 * <p><b>本枚举的 allowedStates 是「出厂默认口径」</b>：运行期实际判定以数据库
 * t_zone_type 配置为准（{@link Position#isStateAllowed} 配置优先、枚举兜底）。
 * 例如把 STORAGE 行配成允许 HAS_RACK，即可让存储区落地空架，无需改代码。</p>
 *
 * 区域语义差异：
 * ┌───────────────────────┬───────────────────────────────────────────┐
 * │ 区域                   │ 允许状态                                   │
 * ├───────────────────────┼───────────────────────────────────────────┤
 * │ INBOUND_BUFFER         │ FREE / HAS_RACK / HAS_RACK_GOODS / LOCKED │
 * │ OUTBOUND_BUFFER        │ FREE / HAS_RACK / HAS_RACK_GOODS / LOCKED │
 * │ OUTBOUND_RACK_BUFFER   │ HAS_RACK / HAS_RACK_GOODS / LOCKED          │
 * │ DOCK                   │ FREE / HAS_RACK / HAS_RACK_GOODS / LOCKED │
 * │ CONVEYOR               │ FREE / HAS_RACK / HAS_RACK_GOODS / LOCKED │
 * │ STORAGE                │ FREE / HAS_RACK_GOODS / LOCKED（默认）    │
 * │                        │ （HAS_RACK 默认禁止；可由 t_zone_type 配置 │
 * │                        │   放开，或 LIFO 链经显式开关放行）          │
 * │ ABNORMAL_AREA          │ FREE / HAS_RACK / HAS_RACK_GOODS / LOCKED │
 * └───────────────────────┴───────────────────────────────────────────┘
 */
public enum ZoneType {

    /** 入库缓存区 — 只参与入库流程（货物来源/空架落点/腾位目标） */
    INBOUND_BUFFER("INBOUND_BUFFER", "入库缓存区",
            EnumSet.of(PositionState.FREE, PositionState.HAS_RACK,
                       PositionState.HAS_RACK_GOODS, PositionState.LOCKED)),

    /** 出库缓存区 — 只参与出库流程（货物落点/空架来源/补空架来源） */
    OUTBOUND_BUFFER("OUTBOUND_BUFFER", "出库缓存区",
            EnumSet.of(PositionState.FREE, PositionState.HAS_RACK,
                       PositionState.HAS_RACK_GOODS, PositionState.LOCKED)),

    /** 出库空架缓存区 — 固定空架专供直运出库，补空架任务不可触碰 */
    OUTBOUND_RACK_BUFFER("OUTBOUND_RACK_BUFFER", "出库空架缓存区",
            EnumSet.of(PositionState.HAS_RACK,
                       PositionState.HAS_RACK_GOODS, PositionState.LOCKED)),

    DOCK("DOCK", "接驳位",
            EnumSet.of(PositionState.FREE, PositionState.HAS_RACK,
                       PositionState.HAS_RACK_GOODS, PositionState.LOCKED)),

    /**
     * 存储区 — 默认禁止 HAS_RACK（存储区无纯空架概念）。
     *
     * <p>该「禁止」只是出厂默认值：若现场需要存储区落地空架，在区域管理页把本行
     * 的 allowedStates 勾上「有空架无货」即可即时生效（数据库配置优先于本枚举）。
     * LIFO 倒库链另有显式开关放行，不受本枚举约束。</p>
     */
    STORAGE("STORAGE", "存储区",
            EnumSet.of(PositionState.FREE,
                       PositionState.HAS_RACK_GOODS, PositionState.LOCKED)),

    /**
     * 异常区 — 任务失败后无法退回原位的货物临时落点。
     *
     * <p>不参与任何正常出入库策略分配（策略链永远不会主动选它），
     * 只由补偿流程显式投递。状态最宽松：既可能落空架（HAS_RACK），
     * 也可能落带托盘货物（HAS_RACK_GOODS），因此四种状态全部允许。</p>
     */
    ABNORMAL_AREA("ABNORMAL_AREA", "异常区",
            EnumSet.of(PositionState.FREE, PositionState.HAS_RACK,
                       PositionState.HAS_RACK_GOODS, PositionState.LOCKED)),

    /**
     * 输送线区 — 输送线/提升机等非车辆搬运段上的库位点。
     *
     * <p>与缓存区/接驳位同属"非存储"区域：不参与上架选位，只作为搬运路径上的中继落点
     * （入：车辆→输送线→外形检测→末端接驳位；出：堆垛机→输送线→车辆接驳位）。</p>
     *
     * <p>输送线"此刻能不能收/能不能取"属于运行期设备条件，由设备就绪证
     * （{@code DispatchGuardProvider}）判断，不在本枚举内表达——枚举只管库位状态合法性。</p>
     *
     * <p>四种状态全部允许：输送线上的点位在装卸/检测过程中会短暂经历各种状态，
     * 口径过严只会让状态更新被静默拒绝，现场难以排查。</p>
     */
    CONVEYOR("CONVEYOR", "输送线区",
            EnumSet.of(PositionState.FREE, PositionState.HAS_RACK,
                       PositionState.HAS_RACK_GOODS, PositionState.LOCKED));

    private final String code;
    private final String desc;
    private final Set<PositionState> allowedStates;

    ZoneType(String code, String desc, Set<PositionState> allowedStates) {
        this.code = code;
        this.desc = desc;
        // 防御性不可变拷贝
        this.allowedStates = Collections.unmodifiableSet(EnumSet.copyOf(allowedStates));
    }

    public String getCode() { return code; }
    public String getDesc() { return desc; }

    /**
     * 判断指定状态在此区域是否合法
     */
    public boolean isValidState(PositionState state) {
        if (state == null) return false;
        return allowedStates.contains(state);
    }

    /**
     * 从区域编码反查枚举
     * @throws IllegalArgumentException 如果编码无效
     */
    public static ZoneType fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("区域编码不能为 null");
        }
        for (ZoneType zt : values()) {
            if (zt.code.equals(code)) return zt;
        }
        throw new IllegalArgumentException("未知区域编码: " + code);
    }

    /**
     * 安全反查枚举，未知编码返回 null 而非抛异常。
     * <p>用于支持数据库动态库区类型（如用户自定义的 test2 等）——这些编码
     * 在枚举中不存在，但 t_zone_type 表中已配置，不应粗暴拒绝。</p>
     *
     * @param code 区域编码
     * @return 匹配的枚举值，或 null（自定义库区）
     */
    public static ZoneType tryFromCode(String code) {
        if (code == null) return null;
        for (ZoneType zt : values()) {
            if (zt.code.equals(code)) return zt;
        }
        return null;
    }
}
