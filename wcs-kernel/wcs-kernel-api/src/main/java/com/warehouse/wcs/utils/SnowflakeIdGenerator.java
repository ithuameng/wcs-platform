package com.warehouse.wcs.utils;

import cn.hutool.core.lang.Snowflake;

/**
 * 雪花ID生成器（单例）
 *
 * 基于Hutool的Snowflake实现，保证全局唯一、时间有序。
 * 使用随机workerId和datacenterId，无需额外配置。
 */
public final class SnowflakeIdGenerator {

    private static final Snowflake SNOWFLAKE = new Snowflake(1, 1);

    private SnowflakeIdGenerator() {
        // 工具类，禁止实例化
    }

    /**
     * 生成下一个雪花ID
     *
     * @return 19位数字字符串
     */
    public static String nextId() {
        return String.valueOf(SNOWFLAKE.nextId());
    }

    /**
     * 生成步骤唯一ID
     *
     * @return STEP_ + 19位雪花ID
     */
    public static String nextStepId() {
        return "STEP_" + nextId();
    }
}
