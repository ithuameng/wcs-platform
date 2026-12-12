package com.warehouse.wcs.service.task.step.signal;

import java.math.BigDecimal;

/**
 * PLC 信号值归一化工具——统一信号比较口径，供 SIGNAL_WAIT（期望值比较）与
 * RUNTIME_GUARD（运行期分支读信号）复用。
 *
 * <p>PLC 侧 BOOL 变量读出的是 Java Boolean，桥接 stringify 后为 {@code "true"/"false"}，
 * 而业务侧习惯写 {@code "1"/"0"}（如 SignalWaitSpec 注释示例）——统一归一后比较；
 * 数值型再做等值兜底（{@code 1 == 1.0}）。字符串型信号归一后仍是精确比较。</p>
 */
public final class SignalValueNormalizer {

    private SignalValueNormalizer() {
    }

    /** 归一化：去空白 → true/false → 1/0 → 数值去尾零；保持原值（trim 后）兜底 */
    public static String normalize(String v) {
        String s = v == null ? null : v.trim();
        if (s == null || s.isEmpty()) {
            return s;
        }
        if ("true".equalsIgnoreCase(s)) {
            return "1";
        }
        if ("false".equalsIgnoreCase(s)) {
            return "0";
        }
        try {
            return new BigDecimal(s).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            return s;
        }
    }
}
