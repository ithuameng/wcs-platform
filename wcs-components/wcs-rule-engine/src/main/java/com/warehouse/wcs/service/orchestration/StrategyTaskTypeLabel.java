package com.warehouse.wcs.service.orchestration;

/**
 * 策略生成任务类型标签的统一口径。
 *
 * <p>优先使用场景流向规则中配置的 taskLabels（如"退货回库"），
 * 策略只负责追加自身后缀，且保证后缀不重复。</p>
 */
public final class StrategyTaskTypeLabel {

    private StrategyTaskTypeLabel() {
    }

    public static String of(String configuredLabel, String suffix, String defaultBase) {
        String base = configuredLabel != null && !configuredLabel.trim().isEmpty()
                ? configuredLabel.trim()
                : defaultBase;
        if (suffix == null || suffix.isEmpty() || base.endsWith(suffix)) {
            return base;
        }
        return base + suffix;
    }
}
