package com.warehouse.wcs.constant;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * API 方法名 ↔ 中文描述的映射（唯一真相源）
 *
 * 之前在 {@code ApiLogAspect}、{@code ApiLogPanel} 和 Vue 端 {@code types.ts}
 * 各自维护了一份完全相同的映射，新增接口时容易漏改导致三方漂移。
 *
 * 现在统一收敛到此常量类，Java 端和前端均以此为数据源头。
 * 前端通过后端接口动态获取，不再硬编码。
 */
public final class ApiDescMap {

    private static final Map<String, String> MAP = new LinkedHashMap<>();

    static {
        // ===== WMS 接口 =====
        MAP.put("bindRack",              "空架绑定仓位");
        MAP.put("bindPallet",            "托盘绑定仓位");
        MAP.put("unbindRack",            "空架解绑仓位");
        MAP.put("unbindPallet",          "托盘解绑仓位");
        MAP.put("createTask",            "接收搬运任务");
        MAP.put("inboundTask",           "接收入库任务");
        MAP.put("outboundTask",          "接收出库任务");
        MAP.put("moveTask",              "接收移库任务");
        MAP.put("cancelTask",            "取消任务");
        // ===== RCS 接口 =====
        MAP.put("rcsTaskResultBack",     "RCS指令任务回传");
        MAP.put("rcsLoadUnLoadPermission", "RCS取卸货权限申请");
        // ===== RCS 出站调用（非 Controller，由 LegacyRcsAdapter 写入） =====
        MAP.put("rcsDispatchTask",       "RCS任务下发");
        MAP.put("rcsCancelTask",         "RCS取消任务");
        MAP.put("rcsResumeReceive",      "RCS恢复接收任务");
        MAP.put("rcsPauseReceive",       "RCS暂停接收任务");
    }

    private ApiDescMap() {}

    /** 根据方法名获取中文描述，未找到时返回原始方法名 */
    public static String getDesc(String methodName) {
        return MAP.getOrDefault(methodName, methodName);
    }

    /** 获取全部 key-label 对（用于前端下拉框选项） */
    public static Map<String, String> entries() {
        return new LinkedHashMap<>(MAP);
    }

    /** 获取所有 API 方法名 */
    public static Set<String> keys() {
        return MAP.keySet();
    }
}
