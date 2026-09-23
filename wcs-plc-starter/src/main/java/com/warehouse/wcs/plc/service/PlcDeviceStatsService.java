package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.plc.entity.PlcDeviceStatsEntity;
import com.warehouse.wcs.plc.mapper.PlcDeviceStatsMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * PLC 设备运行统计服务
 */
@Service
public class PlcDeviceStatsService {

    private final PlcDeviceStatsMapper statsMapper;

    public PlcDeviceStatsService(PlcDeviceStatsMapper statsMapper) {
        this.statsMapper = statsMapper;
    }

    /**
     * 获取或创建今日统计记录
     */
    public PlcDeviceStatsEntity getOrCreateToday(String deviceCode) {
        LocalDate today = LocalDate.now();
        LambdaQueryWrapper<PlcDeviceStatsEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcDeviceStatsEntity::getDeviceCode, deviceCode)
               .eq(PlcDeviceStatsEntity::getStatDate, today);
        PlcDeviceStatsEntity stats = statsMapper.selectOne(wrapper);
        if (stats == null) {
            stats = new PlcDeviceStatsEntity();
            stats.setDeviceCode(deviceCode);
            stats.setStatDate(today);
            stats.setConnectCount(0);
            stats.setDisconnectCount(0);
            stats.setReadCount(0);
            stats.setReadSuccess(0);
            stats.setWriteCount(0);
            stats.setWriteSuccess(0);
            stats.setCurrentStatus("OFFLINE");
            statsMapper.insert(stats);
        }
        return stats;
    }

    /**
     * 记录连接事件
     */
    public void recordConnect(String deviceCode) {
        PlcDeviceStatsEntity stats = getOrCreateToday(deviceCode);
        stats.setConnectCount(stats.getConnectCount() == null ? 1 : stats.getConnectCount() + 1);
        stats.setLastOnlineTime(LocalDateTime.now());
        stats.setCurrentStatus("ONLINE");
        statsMapper.updateById(stats);
    }

    /**
     * 记录断开事件
     */
    public void recordDisconnect(String deviceCode) {
        PlcDeviceStatsEntity stats = getOrCreateToday(deviceCode);
        stats.setDisconnectCount(stats.getDisconnectCount() == null ? 1 : stats.getDisconnectCount() + 1);
        stats.setLastOfflineTime(LocalDateTime.now());
        stats.setCurrentStatus("OFFLINE");
        statsMapper.updateById(stats);
    }

    /**
     * 记录读取结果
     */
    public void recordRead(String deviceCode, boolean success) {
        PlcDeviceStatsEntity stats = getOrCreateToday(deviceCode);
        stats.setReadCount(stats.getReadCount() == null ? 1 : stats.getReadCount() + 1);
        if (success) {
            stats.setReadSuccess(stats.getReadSuccess() == null ? 1 : stats.getReadSuccess() + 1);
            stats.setCurrentStatus("ONLINE");
        }
        statsMapper.updateById(stats);
    }

    /**
     * 记录写入结果
     */
    public void recordWrite(String deviceCode, boolean success) {
        PlcDeviceStatsEntity stats = getOrCreateToday(deviceCode);
        stats.setWriteCount(stats.getWriteCount() == null ? 1 : stats.getWriteCount() + 1);
        if (success) {
            stats.setWriteSuccess(stats.getWriteSuccess() == null ? 1 : stats.getWriteSuccess() + 1);
        }
        statsMapper.updateById(stats);
    }

    /**
     * 获取设备健康状态（含通信成功率）
     */
    public Map<String, Object> getDeviceHealth(String deviceCode) {
        PlcDeviceStatsEntity stats = getOrCreateToday(deviceCode);
        Map<String, Object> result = new HashMap<>();
        result.put("deviceCode", stats.getDeviceCode());
        result.put("currentStatus", stats.getCurrentStatus());
        result.put("lastOnlineTime", stats.getLastOnlineTime());
        result.put("lastOfflineTime", stats.getLastOfflineTime());
        result.put("connectCount", stats.getConnectCount());
        result.put("disconnectCount", stats.getDisconnectCount());

        // 通信成功率
        int totalRead = (stats.getReadCount() == null ? 0 : stats.getReadCount());
        int successRead = (stats.getReadSuccess() == null ? 0 : stats.getReadSuccess());
        double readRate = totalRead > 0 ? (double) successRead / totalRead * 100 : 0;
        result.put("readSuccessCount", successRead);
        result.put("readTotalCount", totalRead);
        result.put("readSuccessRate", Math.round(readRate * 100.0) / 100.0);

        int totalWrite = (stats.getWriteCount() == null ? 0 : stats.getWriteCount());
        int successWrite = (stats.getWriteSuccess() == null ? 0 : stats.getWriteSuccess());
        double writeRate = totalWrite > 0 ? (double) successWrite / totalWrite * 100 : 0;
        result.put("writeSuccessCount", successWrite);
        result.put("writeTotalCount", totalWrite);
        result.put("writeSuccessRate", Math.round(writeRate * 100.0) / 100.0);

        return result;
    }

    /**
     * 获取所有设备健康状态列表
     */
    public Map<String, Object> getAllDeviceHealthList() {
        List<PlcDeviceStatsEntity> statsList = statsMapper.selectList(null);
        Map<String, Object> resultMap = new HashMap<>();
        for (PlcDeviceStatsEntity stats : statsList) {
            Map<String, Object> health = new HashMap<>();
            health.put("deviceCode", stats.getDeviceCode());
            health.put("currentStatus", stats.getCurrentStatus());
            health.put("lastOnlineTime", stats.getLastOnlineTime());
            health.put("lastOfflineTime", stats.getLastOfflineTime());
            int totalRead = (stats.getReadCount() == null ? 0 : stats.getReadCount());
            int successRead = (stats.getReadSuccess() == null ? 0 : stats.getReadSuccess());
            double readRate = totalRead > 0 ? (double) successRead / totalRead * 100 : 0;
            health.put("readSuccessRate", Math.round(readRate * 100.0) / 100.0);
            health.put("connectCount", stats.getConnectCount());

            // 健康评分: 在线=100, 未连接=0, 掉线过=50
            int score;
            if ("ONLINE".equals(stats.getCurrentStatus())) {
                score = 100;
            } else if (stats.getLastOnlineTime() != null) {
                score = 50;
            } else {
                score = 0;
            }
            health.put("healthScore", score);
            resultMap.put(stats.getDeviceCode(), health);
        }
        return resultMap;
    }
}
