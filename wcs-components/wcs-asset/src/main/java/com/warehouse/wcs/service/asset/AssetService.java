package com.warehouse.wcs.service.asset;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.AssetEntity;
import com.warehouse.wcs.entity.AssetTypeEntity;
import com.warehouse.wcs.mapper.AssetMapper;
import com.warehouse.wcs.mapper.AssetTypeMapper;
import com.warehouse.wcs.model.AssetStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 载具台账服务（P4-4）。
 *
 * <p>定位：把"某个托盘/货架现在在哪、是否在途、是不是丢了"变成可查询的数据。</p>
 *
 * <p><b>单写入口</b>：库位↔载具绑定的真相源是 {@code PositionService.setPalletCode}（内存 + t_location），
 * 本服务只做被动同步（{@link #applyPalletBinding}）与人工维护（登记/丢失/启用）。
 * 因此任何"绑定到库位 / 从库位解绑"都必须调用 {@code PositionService.bindPallet/unbindPallet/setPalletCode}，
 * 不要直接改本表的 position_code。</p>
 */
@Service
public class AssetService {

    private static final Logger log = LoggerFactory.getLogger(AssetService.class);

    /** 统计时最多加载的台账条数（防御性上限，正常量级几百~几千） */
    private static final int STATS_SCAN_LIMIT = 20000;

    private final AssetMapper assetMapper;
    private final AssetTypeMapper assetTypeMapper;

    @Autowired
    public AssetService(AssetMapper assetMapper, AssetTypeMapper assetTypeMapper) {
        this.assetMapper = assetMapper;
        this.assetTypeMapper = assetTypeMapper;
    }

    // ==================== 被动同步（由 AssetLedgerHook 驱动） ====================

    /**
     * 库位上的载具码发生变化：新码落到该库位、旧码解除该库位绑定。
     *
     * <p>幂等：重复上报同一关系不会产生重复行；台账缺行时自动补建（视为新投入使用的载具）。</p>
     */
    public void applyPalletBinding(String positionCode, String zoneCode,
                                   String oldPalletCode, String newPalletCode) {
        if (notBlank(newPalletCode) && !newPalletCode.equals(oldPalletCode)) {
            AssetEntity asset = findByCode(newPalletCode);
            if (asset == null) {
                asset = new AssetEntity();
                asset.setAssetCode(newPalletCode);
                asset.setStatus(AssetStatus.IDLE.name());
                asset.setPositionCode(positionCode);
                asset.setZoneCode(zoneCode);
                asset.setEnabled(1);
                asset.setRemark("系统自动登记（库位绑定）");
                assetMapper.insert(asset);
                log.info("[载具台账] 自动登记: code={}, position={}", newPalletCode, positionCode);
            } else {
                asset.setPositionCode(positionCode);
                asset.setZoneCode(zoneCode);
                // 丢失标记不做自动翻转：人工标记优先，等人工确认找回
                if (!AssetStatus.MISSING.name().equals(asset.getStatus())) {
                    asset.setStatus(AssetStatus.IDLE.name());
                }
                assetMapper.updateById(asset);
                log.debug("[载具台账] 位置刷新: code={}, position={}", newPalletCode, positionCode);
            }
        }

        if (notBlank(oldPalletCode) && !oldPalletCode.equals(newPalletCode)) {
            AssetEntity old = findByCode(oldPalletCode);
            // 只在"确实还挂在该库位"时解绑，防止并发转移把别人的位置清掉
            if (old != null && positionCode != null && positionCode.equals(old.getPositionCode())) {
                old.setPositionCode(null);
                old.setZoneCode(null);
                assetMapper.updateById(old);
                log.debug("[载具台账] 解除库位绑定: code={}, formerPosition={}", oldPalletCode, positionCode);
            }
        }
    }

    /** 载具被任务占用：状态转 IN_USE 并记录任务号 */
    public void occupy(String taskNo, String palletCode) {
        if (!notBlank(taskNo) || !notBlank(palletCode)) {
            return;
        }
        AssetEntity asset = findByCode(palletCode);
        if (asset == null) {
            asset = new AssetEntity();
            asset.setAssetCode(palletCode);
            asset.setStatus(AssetStatus.IN_USE.name());
            asset.setBindTaskNo(taskNo);
            asset.setEnabled(1);
            asset.setRemark("系统自动登记（任务占用）");
            assetMapper.insert(asset);
            log.info("[载具台账] 任务占用自动登记: code={}, taskNo={}", palletCode, taskNo);
            return;
        }
        asset.setStatus(AssetStatus.IN_USE.name());
        asset.setBindTaskNo(taskNo);
        assetMapper.updateById(asset);
    }

    /** 任务结束（完成/取消）：释放该任务占用的所有载具 */
    public int releaseByTask(String taskNo) {
        if (!notBlank(taskNo)) {
            return 0;
        }
        List<AssetEntity> bound = assetMapper.selectList(new LambdaQueryWrapper<AssetEntity>()
                .eq(AssetEntity::getBindTaskNo, taskNo));
        int released = 0;
        for (AssetEntity asset : bound) {
            asset.setBindTaskNo(null);
            if (AssetStatus.IN_USE.name().equals(asset.getStatus())) {
                asset.setStatus(AssetStatus.IDLE.name());
            }
            assetMapper.updateById(asset);
            released++;
        }
        if (released > 0) {
            log.info("[载具台账] 任务释放载具 {} 个: taskNo={}", released, taskNo);
        }
        return released;
    }

    // ==================== 查询 ====================

    public AssetEntity findByCode(String assetCode) {
        if (!notBlank(assetCode)) {
            return null;
        }
        List<AssetEntity> list = assetMapper.selectList(new LambdaQueryWrapper<AssetEntity>()
                .eq(AssetEntity::getAssetCode, assetCode)
                .last("limit 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 台账列表。
     *
     * @param zoneCode  区域编码（模糊匹配，可空）
     * @param assetType 载具类型（精确，可空）
     * @param status    IDLE/IN_USE/MISSING（可空）
     * @param keyword   载具码/库位码/任务号模糊（可空）
     * @param limit     最大条数（默认 200，上限 1000）
     */
    public List<AssetEntity> list(String zoneCode, String assetType, String status,
                                  String keyword, Integer limit) {
        return list(zoneCode, assetType, status, keyword, limit, null);
    }

    /**
     * 台账分页列表（配合 {@link #count} 使用，供前端分页查询）。
     *
     * @param limit  每页条数（默认 200，上限 1000）
     * @param offset 偏移量（从 0 开始，可空=第一页）
     */
    public List<AssetEntity> list(String zoneCode, String assetType, String status,
                                  String keyword, Integer limit, Integer offset) {
        int cap = limit == null || limit <= 0 ? 200 : Math.min(limit, 1000);
        int start = offset == null || offset < 0 ? 0 : offset;
        LambdaQueryWrapper<AssetEntity> qw = buildQuery(zoneCode, assetType, status, keyword);
        qw.orderByAsc(AssetEntity::getZoneCode).orderByAsc(AssetEntity::getAssetCode);
        qw.last("limit " + start + "," + cap);
        return assetMapper.selectList(qw);
    }

    /** 同一筛选条件下的台账总条数（不受 limit/offset 影响，供分页器显示总数） */
    public long count(String zoneCode, String assetType, String status, String keyword) {
        Long n = assetMapper.selectCount(buildQuery(zoneCode, assetType, status, keyword));
        return n == null ? 0L : n;
    }

    /** 列表与计数共用的筛选条件，保证两者口径完全一致 */
    private LambdaQueryWrapper<AssetEntity> buildQuery(String zoneCode, String assetType,
                                                       String status, String keyword) {
        LambdaQueryWrapper<AssetEntity> qw = new LambdaQueryWrapper<>();
        if (notBlank(zoneCode)) {
            qw.likeRight(AssetEntity::getZoneCode, zoneCode);
        }
        if (notBlank(assetType)) {
            qw.eq(AssetEntity::getAssetType, assetType);
        }
        if (notBlank(status)) {
            qw.eq(AssetEntity::getStatus, status.trim().toUpperCase());
        }
        if (notBlank(keyword)) {
            String kw = keyword.trim();
            qw.and(w -> w.like(AssetEntity::getAssetCode, kw)
                    .or().like(AssetEntity::getPositionCode, kw)
                    .or().like(AssetEntity::getBindTaskNo, kw));
        }
        return qw;
    }

    /** 载具类型字典（启用优先，按 sort_no 排序） */
    public List<AssetTypeEntity> listTypes() {
        return assetTypeMapper.selectList(new LambdaQueryWrapper<AssetTypeEntity>()
                .orderByAsc(AssetTypeEntity::getSortNo));
    }

    /**
     * 按区域 / 状态聚合，供水位控制与看板使用。
     *
     * <p>返回结构：{@code total/idle/inUse/missing} 四个总量 + {@code byZone} 明细数组。</p>
     */
    public Map<String, Object> stats() {
        List<AssetEntity> all = assetMapper.selectList(new LambdaQueryWrapper<AssetEntity>()
                .last("limit " + STATS_SCAN_LIMIT));

        long idle = 0;
        long inUse = 0;
        long missing = 0;
        Map<String, long[]> zoneAgg = new TreeMap<>();
        for (AssetEntity asset : all) {
            String status = asset.getStatus();
            String zone = asset.getZoneCode() == null || asset.getZoneCode().isEmpty()
                    ? "(未绑定)" : asset.getZoneCode();
            long[] cell = zoneAgg.computeIfAbsent(zone, k -> new long[3]);
            if (AssetStatus.IN_USE.name().equals(status)) {
                inUse++;
                cell[1]++;
            } else if (AssetStatus.MISSING.name().equals(status)) {
                missing++;
                cell[2]++;
            } else {
                idle++;
                cell[0]++;
            }
        }

        List<Map<String, Object>> byZone = new ArrayList<>(zoneAgg.size());
        for (Map.Entry<String, long[]> e : zoneAgg.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("zoneCode", e.getKey());
            row.put("idle", e.getValue()[0]);
            row.put("inUse", e.getValue()[1]);
            row.put("missing", e.getValue()[2]);
            row.put("total", e.getValue()[0] + e.getValue()[1] + e.getValue()[2]);
            byZone.add(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", all.size());
        result.put("idle", idle);
        result.put("inUse", inUse);
        result.put("missing", missing);
        result.put("byZone", byZone);
        return result;
    }

    // ==================== 人工维护 ====================

    /** 手工登记载具（positionCode 可空；非空时仅记录，绑定关系仍以库位 palletCode 为准） */
    public AssetEntity create(AssetEntity asset) {
        if (asset == null || !notBlank(asset.getAssetCode())) {
            throw new IllegalArgumentException("载具编码不能为空");
        }
        String code = asset.getAssetCode().trim();
        if (findByCode(code) != null) {
            throw new IllegalArgumentException("载具已存在: " + code);
        }
        asset.setId(null);
        asset.setAssetCode(code);
        if (!notBlank(asset.getStatus())) {
            asset.setStatus(AssetStatus.IDLE.name());
        }
        if (asset.getEnabled() == null) {
            asset.setEnabled(1);
        }
        if (notBlank(asset.getPositionCode()) && findOccupant(asset.getPositionCode(), code) != null) {
            throw new IllegalArgumentException("库位已被其他载具占用: " + asset.getPositionCode());
        }
        assetMapper.insert(asset);
        log.info("[载具台账] 人工登记: code={}, type={}, position={}",
                code, asset.getAssetType(), asset.getPositionCode());
        return asset;
    }

    /** 修改载具（编码/位置不可改：编码是主键语义，位置必须走库位绑定） */
    public AssetEntity update(String assetCode, AssetEntity patch) {
        AssetEntity asset = findByCode(assetCode);
        if (asset == null) {
            throw new IllegalArgumentException("载具不存在: " + assetCode);
        }
        if (patch != null) {
            if (patch.getAssetType() != null) {
                asset.setAssetType(patch.getAssetType());
            }
            if (patch.getRcsCode() != null) {
                asset.setRcsCode(patch.getRcsCode());
            }
            if (patch.getEnabled() != null) {
                asset.setEnabled(patch.getEnabled());
            }
            if (patch.getRemark() != null) {
                asset.setRemark(patch.getRemark());
            }
        }
        assetMapper.updateById(asset);
        return asset;
    }

    /** 删除载具：仅允许"空闲且未绑定库位"的载具，避免删掉在途资产 */
    public void delete(String assetCode) {
        AssetEntity asset = findByCode(assetCode);
        if (asset == null) {
            throw new IllegalArgumentException("载具不存在: " + assetCode);
        }
        if (notBlank(asset.getBindTaskNo())) {
            throw new IllegalArgumentException("载具被任务占用中，不能删除: " + asset.getBindTaskNo());
        }
        if (notBlank(asset.getPositionCode())) {
            throw new IllegalArgumentException("载具仍绑定库位 " + asset.getPositionCode() + "，请先解绑");
        }
        assetMapper.deleteById(asset.getId());
    }

    /** 标记丢失（盘亏/损坏）；保留最后已知位置便于排查 */
    public AssetEntity markMissing(String assetCode, String remark) {
        AssetEntity asset = findByCode(assetCode);
        if (asset == null) {
            throw new IllegalArgumentException("载具不存在: " + assetCode);
        }
        asset.setStatus(AssetStatus.MISSING.name());
        if (notBlank(remark)) {
            asset.setRemark(remark);
        }
        assetMapper.updateById(asset);
        log.warn("[载具台账] 标记丢失: code={}, lastPosition={}", assetCode, asset.getPositionCode());
        return asset;
    }

    /** 标记找回：转回 IDLE（位置由后续库位绑定刷新） */
    public AssetEntity markFound(String assetCode, String remark) {
        AssetEntity asset = findByCode(assetCode);
        if (asset == null) {
            throw new IllegalArgumentException("载具不存在: " + assetCode);
        }
        asset.setStatus(AssetStatus.IDLE.name());
        if (notBlank(remark)) {
            asset.setRemark(remark);
        }
        assetMapper.updateById(asset);
        log.info("[载具台账] 标记找回: code={}", assetCode);
        return asset;
    }

    /** 保存载具类型（typeCode 唯一；id 为空新增，否则更新） */
    public AssetTypeEntity saveType(AssetTypeEntity type) {
        if (type == null || !notBlank(type.getTypeCode())) {
            throw new IllegalArgumentException("载具类型编码不能为空");
        }
        type.setTypeCode(type.getTypeCode().trim().toUpperCase());
        AssetTypeEntity exist = assetTypeMapper.selectOne(new LambdaQueryWrapper<AssetTypeEntity>()
                .eq(AssetTypeEntity::getTypeCode, type.getTypeCode())
                .last("limit 1"));
        if (type.getId() == null) {
            if (exist != null) {
                throw new IllegalArgumentException("载具类型已存在: " + type.getTypeCode());
            }
            if (type.getEnabled() == null) {
                type.setEnabled(1);
            }
            if (type.getSortNo() == null) {
                type.setSortNo(0);
            }
            assetTypeMapper.insert(type);
        } else {
            if (exist != null && !exist.getId().equals(type.getId())) {
                throw new IllegalArgumentException("载具类型编码已被占用: " + type.getTypeCode());
            }
            assetTypeMapper.updateById(type);
        }
        return type;
    }

    /** 删除载具类型：仍被台账引用时拒绝，避免脏引用 */
    public void deleteType(Long id) {
        AssetTypeEntity type = assetTypeMapper.selectById(id);
        if (type == null) {
            throw new IllegalArgumentException("载具类型不存在: " + id);
        }
        Long used = assetMapper.selectCount(new LambdaQueryWrapper<AssetEntity>()
                .eq(AssetEntity::getAssetType, type.getTypeCode()));
        if (used != null && used > 0) {
            throw new IllegalArgumentException("载具类型仍被 " + used + " 个载具使用，不能删除: " + type.getTypeCode());
        }
        assetTypeMapper.deleteById(id);
    }

    /** 查询某库位上已登记的载具（排除指定编码） */
    private AssetEntity findOccupant(String positionCode, String excludeCode) {
        LambdaQueryWrapper<AssetEntity> qw = new LambdaQueryWrapper<AssetEntity>()
                .eq(AssetEntity::getPositionCode, positionCode);
        if (notBlank(excludeCode)) {
            qw.ne(AssetEntity::getAssetCode, excludeCode);
        }
        qw.last("limit 1");
        List<AssetEntity> list = assetMapper.selectList(qw);
        return list.isEmpty() ? null : list.get(0);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }
}
