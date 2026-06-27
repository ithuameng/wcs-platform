package com.warehouse.simulator.config;

import com.warehouse.simulator.model.StepType;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AGV 车队配置（Spring Bean）
 *
 * 从 application.yml 读取 wcs.agv.fleet 配置，支持多台潜伏/搬运 AGV。
 * 默认无配置时自动回退到单台模式（LATENT-01 / CARRY-01）。
 *
 * 示例配置：
 * <pre>
 * wcs:
 *   agv:
 *     fleet:
 *       latent:
 *         - id: "LATENT-01"
 *         - id: "LATENT-02"
 *       carry:
 *         - id: "CARRY-01"
 * </pre>
 */
@Component
@Getter
@Setter
@ConfigurationProperties(prefix = "wcs.agv.fleet")
public class AgvFleetConfig {

    private static final Logger log = LoggerFactory.getLogger(AgvFleetConfig.class);

    /** 潜伏AGV 列表 */
    private List<AgvInfo> latent = new ArrayList<>();

    /** 搬运AGV 列表 */
    private List<AgvInfo> carry = new ArrayList<>();

    /** 所有 AGV（按类型分组，保持配置顺序） */
    private final Map<StepType, List<AgvInfo>> typeGroup = new LinkedHashMap<>();

    @PostConstruct
    public void init() {
        // 默认单台：配置为空时自动补一格
        if (latent == null || latent.isEmpty()) {
            latent = new ArrayList<>();
            latent.add(new AgvInfo("LATENT-01"));
            log.info("潜伏AGV 未配置，自动默认: [LATENT-01]");
        }
        if (carry == null || carry.isEmpty()) {
            carry = new ArrayList<>();
            carry.add(new AgvInfo("CARRY-01"));
            log.info("搬运AGV 未配置，自动默认: [CARRY-01]");
        }

        // 去重校验（同一个 id 不能出现多次）
        Map<String, Integer> idCount = new LinkedHashMap<>();
        for (AgvInfo info : latent) {
            idCount.merge(info.getId(), 1, Integer::sum);
        }
        for (AgvInfo info : carry) {
            idCount.merge(info.getId(), 1, Integer::sum);
        }
        for (Map.Entry<String, Integer> e : idCount.entrySet()) {
            if (e.getValue() > 1) {
                throw new IllegalStateException("AGV ID 重复: " + e.getKey() + " 出现了 " + e.getValue() + " 次");
            }
        }

        typeGroup.put(StepType.LATENT, Collections.unmodifiableList(latent));
        typeGroup.put(StepType.CARRY, Collections.unmodifiableList(carry));

        log.info("AGV 车队初始化完成: 潜伏={}台, 搬运={}台",
                latent.size(), carry.size());
        for (AgvInfo info : latent)  log.info("  潜伏AGV: {}", info.getId());
        for (AgvInfo info : carry)   log.info("  搬运AGV: {}", info.getId());
    }

    /** 根据类型获取 AGV 列表 */
    public List<AgvInfo> getByType(StepType type) {
        return typeGroup.getOrDefault(type, Collections.emptyList());
    }

    /** 获取所有 AGV（潜伏在前，搬运在后） */
    public List<AgvInfo> getAll() {
        List<AgvInfo> all = new ArrayList<>();
        all.addAll(latent);
        all.addAll(carry);
        return all;
    }

    /** 单台 AGV 信息 */
    @Getter
    @Setter
    public static class AgvInfo {
        /** AGV 唯一标识，如 LATENT-01 */
        private String id;

        public AgvInfo() {}

        public AgvInfo(String id) {
            this.id = id;
        }

        @Override
        public String toString() {
            return "AgvInfo{id=" + id + "}";
        }
    }
}
