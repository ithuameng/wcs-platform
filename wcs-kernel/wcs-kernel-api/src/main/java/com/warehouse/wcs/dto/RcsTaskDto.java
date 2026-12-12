package com.warehouse.wcs.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class RcsTaskDto implements Serializable {

    /**
     * 流⽔号 唯⼀ 重复时,幂等处理
     */
    private String batchNumber;

    /**
     * 任务类型
     */
    private String type;

    /**
     * 起始点位
     */
    private String sourceCode;

    /**
     * 目标点位
     */
    private String targetCode;

    /**
     * 机器人id,可不填.需指定机器人完成时可传
     */
    private String robotId;

    /**
     * 恢复任务派发
     */
    private String preCommand;

    /**
     * 暂停任务派发
     */
    private String postCommand;

    /**
     * 允许低电量执⾏任务
     */
    private Boolean allowLowBattery;

    /**
     * 仓位高度上限
     */
    private Integer shelfHeightUpperLimit;

    /**
     * 机器⼈标签
     */
    private String robotTags;

    /**
     * 任务优先级：数值越大越优先
     * 不传时 RCS 默认为 0
     */
    private Integer priority;
}
