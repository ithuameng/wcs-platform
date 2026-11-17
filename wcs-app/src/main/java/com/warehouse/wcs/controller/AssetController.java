package com.warehouse.wcs.controller;

import com.warehouse.wcs.entity.AssetEntity;
import com.warehouse.wcs.entity.AssetTypeEntity;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.service.asset.AssetService;
import com.warehouse.wcs.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 载具台账 REST API（P4-4）。
 *
 * <p>路径前缀：{@code /api/asset}。</p>
 *
 * <p><b>绑定语义</b>：库位↔载具的绑定真相源是 {@code Position.palletCode}，
 * 本控制器的 {@code bind/unbind} 只是转调 {@code PositionService}，
 * 台账（t_asset）由 {@code AssetLedgerHook} 被动同步，不在此处直接改 position_code。</p>
 */
@RestController
@RequestMapping("/api/asset")
public class AssetController {

    private static final Logger log = LoggerFactory.getLogger(AssetController.class);

    private final AssetService assetService;
    private final PositionService positionService;

    public AssetController(AssetService assetService, PositionService positionService) {
        this.assetService = assetService;
        this.positionService = positionService;
    }

    // ==================== 查询 ====================

    /**
     * 台账列表（分页）。
     *
     * @param zoneCode  区域编码（前缀匹配，可空）
     * @param assetType 载具类型（精确，可空）
     * @param status    IDLE / IN_USE / MISSING（可空）
     * @param keyword   载具码 / 库位码 / 任务号 模糊（可空）
     * @param limit     每页条数（默认 200，上限 1000）
     * @param offset    偏移量（从 0 开始，可空=第一页）
     * @return {@code data} 为当前页数据，{@code total} 为同筛选条件下的总条数（不受分页影响）
     */
    @GetMapping("/list")
    public Map<String, Object> list(@RequestParam(required = false) String zoneCode,
                                    @RequestParam(required = false) String assetType,
                                    @RequestParam(required = false) String status,
                                    @RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) Integer limit,
                                    @RequestParam(required = false) Integer offset) {
        List<AssetEntity> data = assetService.list(zoneCode, assetType, status, keyword, limit, offset);
        long total = assetService.count(zoneCode, assetType, status, keyword);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", data);
        result.put("total", total);
        return result;
    }

    /** 按区域/状态的载具统计（总量 + byZone 明细） */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", assetService.stats());
        return result;
    }

    /** 载具类型字典 */
    @GetMapping("/types")
    public Map<String, Object> types() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", assetService.listTypes());
        return result;
    }

    /** 载具详情（含最后已知位置与占用任务号） */
    @GetMapping("/{assetCode}")
    public Map<String, Object> detail(@PathVariable String assetCode) {
        Map<String, Object> result = new LinkedHashMap<>();
        AssetEntity asset = assetService.findByCode(assetCode);
        if (asset == null) {
            result.put("success", false);
            result.put("message", "载具不存在: " + assetCode);
        } else {
            result.put("success", true);
            result.put("data", asset);
        }
        return result;
    }

    // ==================== 台账维护 ====================

    /**
     * 从当前库位快照反补台账（首次启用台账 / 导入历史库位后执行一次）。
     *
     * <p>只补"库位上有载具码、台账里还没有"的行；已有台账行不动，避免覆盖人工维护的类型/备注/丢失标记。</p>
     */
    @PostMapping("/sync-positions")
    public Map<String, Object> syncPositions() {
        int scanned = 0;
        int registered = 0;
        for (Position pos : positionService.getAllPositions().values()) {
            String palletCode = pos.getPalletCode();
            if (palletCode == null || palletCode.trim().isEmpty()) {
                continue;
            }
            scanned++;
            if (assetService.findByCode(palletCode) != null) {
                continue;
            }
            assetService.applyPalletBinding(pos.getPositionCode(), pos.getZoneCode(), null, palletCode);
            registered++;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "台账反补完成: 扫描库位载具 " + scanned + " 个，新登记 " + registered + " 个");
        result.put("scanned", scanned);
        result.put("registered", registered);
        return result;
    }

    /** 新增/修改载具（带 id 为修改；编码与位置不可通过此接口改） */
    @PostMapping("/save")
    public Map<String, Object> save(@RequestBody AssetEntity asset) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            AssetEntity saved;
            if (asset != null && asset.getId() != null) {
                AssetEntity current = assetService.findByCode(asset.getAssetCode());
                if (current == null) {
                    result.put("success", false);
                    result.put("message", "载具不存在: " + asset.getAssetCode());
                    return result;
                }
                saved = assetService.update(current.getAssetCode(), asset);
            } else {
                saved = assetService.create(asset);
            }
            result.put("success", true);
            result.put("message", "载具已保存: " + saved.getAssetCode());
            result.put("data", saved);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    /** 删除载具（仅空闲且未绑定库位/未被任务占用时可删） */
    @PostMapping("/delete/{assetCode}")
    public Map<String, Object> delete(@PathVariable String assetCode) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            assetService.delete(assetCode);
            result.put("success", true);
            result.put("message", "载具已删除: " + assetCode);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    /** 标记丢失（盘亏/损坏），保留最后已知位置便于排查 */
    @PostMapping("/{assetCode}/missing")
    public Map<String, Object> markMissing(@PathVariable String assetCode,
                                           @RequestParam(required = false) String remark) {
        return simpleOp("标记丢失", assetCode, () -> assetService.markMissing(assetCode, remark));
    }

    /** 标记找回 → 转回 IDLE */
    @PostMapping("/{assetCode}/found")
    public Map<String, Object> markFound(@PathVariable String assetCode,
                                         @RequestParam(required = false) String remark) {
        return simpleOp("标记找回", assetCode, () -> assetService.markFound(assetCode, remark));
    }

    // ==================== 库位绑定（转调 PositionService） ====================

    /**
     * 把载具绑定到库位。
     *
     * <p>真相源在库位侧：{@code PositionService.bindPallet} 成功后由台账钩子刷新本表。</p>
     */
    @PostMapping("/{assetCode}/bind")
    public Map<String, Object> bind(@PathVariable String assetCode,
                                    @RequestParam String positionCode) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            Position pos = positionService.bindPallet(positionCode, assetCode);
            if (pos == null) {
                result.put("success", false);
                result.put("message", "绑定失败: 库位不存在或载具状态不允许绑定 (" + positionCode + ")");
                return result;
            }
            result.put("success", true);
            result.put("message", "载具 " + assetCode + " 已绑定库位 " + positionCode);
            result.put("data", assetService.findByCode(assetCode));
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "绑定失败: " + e.getMessage());
        }
        return result;
    }

    /**
     * 从库位解绑载具。
     *
     * @param positionCode 库位编码；缺省时取台账中该载具的当前库位
     */
    @PostMapping("/{assetCode}/unbind")
    public Map<String, Object> unbind(@PathVariable String assetCode,
                                      @RequestParam(required = false) String positionCode) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            String targetPosition = positionCode;
            if (targetPosition == null || targetPosition.trim().isEmpty()) {
                AssetEntity asset = assetService.findByCode(assetCode);
                targetPosition = asset != null ? asset.getPositionCode() : null;
            }
            if (targetPosition == null || targetPosition.trim().isEmpty()) {
                result.put("success", false);
                result.put("message", "载具未绑定库位，无需解绑: " + assetCode);
                return result;
            }
            Position pos = positionService.unbindPallet(targetPosition, assetCode);
            if (pos == null) {
                result.put("success", false);
                result.put("message", "解绑失败: 库位不存在或托盘码不匹配 (" + targetPosition + ")");
                return result;
            }
            result.put("success", true);
            result.put("message", "载具 " + assetCode + " 已从库位 " + targetPosition + " 解绑");
            result.put("data", assetService.findByCode(assetCode));
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "解绑失败: " + e.getMessage());
        }
        return result;
    }

    // ==================== 载具类型字典 ====================

    /** 新增/修改载具类型（带 id 为修改） */
    @PostMapping("/type/save")
    public Map<String, Object> saveType(@RequestBody AssetTypeEntity type) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            AssetTypeEntity saved = assetService.saveType(type);
            result.put("success", true);
            result.put("message", "载具类型已保存: " + saved.getTypeCode());
            result.put("data", saved);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    /** 删除载具类型（仍被台账引用时拒绝） */
    @PostMapping("/type/delete/{id}")
    public Map<String, Object> deleteType(@PathVariable Long id) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            assetService.deleteType(id);
            result.put("success", true);
            result.put("message", "载具类型已删除: " + id);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", e.getMessage());
        }
        return result;
    }

    private Map<String, Object> simpleOp(String action, String assetCode, java.util.concurrent.Callable<AssetEntity> op) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            AssetEntity asset = op.call();
            result.put("success", true);
            result.put("message", action + "成功: " + assetCode);
            result.put("data", asset);
        } catch (Exception e) {
            log.warn("[载具台账] {}失败: code={}, err={}", action, assetCode, e.getMessage());
            result.put("success", false);
            result.put("message", action + "失败: " + e.getMessage());
        }
        return result;
    }
}
