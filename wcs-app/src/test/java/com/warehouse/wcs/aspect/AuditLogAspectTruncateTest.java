package com.warehouse.wcs.aspect;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 审计字段截断后必须真正不超过列长（result varchar(500)）。 */
class AuditLogAspectTruncateTest {

    @Test
    @DisplayName("截断结果长度不超过目标列长")
    void truncateNeverExceedsMaxLen() {
        String longText = "x".repeat(3000);
        assertThat(AuditLogAspect.truncate(longText, 500).length()).isLessThanOrEqualTo(500);
        assertThat(AuditLogAspect.truncate(longText, 4000).length()).isLessThanOrEqualTo(4000);
        assertThat(AuditLogAspect.truncate("short", 500)).isEqualTo("short");
        assertThat(AuditLogAspect.truncate(null, 500)).isNull();
    }
}
