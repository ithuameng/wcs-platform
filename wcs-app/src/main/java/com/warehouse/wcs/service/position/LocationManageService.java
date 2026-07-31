package com.warehouse.wcs.service.position;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.service.config.ZoneTypeConfigService;
import com.warehouse.wcs.mapper.LocationMapper;
import com.warehouse.wcs.entity.LocationEntity;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * 库位管理：批量生成 + 单条 增 / 删 / 改。
 *
 * 设计要点：
 *  - 所有写操作都经由 PositionService，保证「内存镜像 (positionMap)」与
 *    MySQL (t_location) 双向一致，前端 locations.html 与 JavaFX 网格自动同步。
 *  - LOCKED（被任务锁定的库位）禁止删除、禁止改区域类型、禁止改状态（规则 #3）。
 *  - 批量生成仅产出 STORAGE 区域（用户后续可手动改类型）。
 *  - 编码规则完全用户自定义（前缀 / 分隔符 / 巷道前缀 / 各维度补零宽度）。
 */
@Service
public class LocationManageService {

    private static final int MAX_GENERATE = 200_000; // 安全阀，防止误填超大范围

    private final PositionService positionService;
    private final LocationMapper locationMapper;
    private final ZoneTypeConfigService zoneTypeConfigService;

    public LocationManageService(PositionService positionService,
                                 LocationMapper locationMapper,
                                 ZoneTypeConfigService zoneTypeConfigService) {
        this.positionService = positionService;
        this.locationMapper = locationMapper;
        this.zoneTypeConfigService = zoneTypeConfigService;
    }

    // ============ 批量生成 ============

    public Map<String, Object> batchGenerate(Map<String, Object> body) {
        String prefix = str(body.get("prefix"), "ST");
        String separator = str(body.get("separator"), "-");
        String aislePrefix = str(body.get("aislePrefix"), "A");
        int aislePad = intOf(body.get("aislePad"), 2);
        int rowPad = intOf(body.get("rowPad"), 2);
        int colPad = intOf(body.get("colPad"), 2);
        int layerPad = intOf(body.get("layerPad"), 0);

        int aisleMin = intOf(body.get("aisleMin"), 5);
        int aisleMax = intOf(body.get("aisleMax"), 6);
        int rowMin = intOf(body.get("rowMin"), 1);
        int rowMax = intOf(body.get("rowMax"), 2);
        int colMin = intOf(body.get("colMin"), 1);
        int colMax = intOf(body.get("colMax"), 15);
        int layerMin = intOf(body.get("layerMin"), 1);
        int layerMax = intOf(body.get("layerMax"), 4);

        if (aisleMin > aisleMax || rowMin > rowMax || colMin > colMax || layerMin > layerMax) {
            return fail("范围不合法：起始值必须 ≤ 结束值");
        }
        long total = (long) (aisleMax - aisleMin + 1) * (rowMax - rowMin + 1)
                * (colMax - colMin + 1) * (layerMax - layerMin + 1);
        if (total > MAX_GENERATE) {
            return fail("生成数量过大（" + total + "），已超过上限 " + MAX_GENERATE + "，请缩小范围");
        }

        int generated = 0, skipped = 0;
        for (int a = aisleMin; a <= aisleMax; a++) {
            String aisleCode = aislePrefix + pad(a, aislePad);
            for (int r = rowMin; r <= rowMax; r++) {
                for (int c = colMin; c <= colMax; c++) {
                    for (int l = layerMin; l <= layerMax; l++) {
                        String code = prefix + separator
                                + pad(a, aislePad) + separator
                                + pad(r, rowPad) + separator
                                + pad(c, colPad) + separator
                                + pad(l, layerPad);

                        if (positionService.getPosition(code) != null) {
                            skipped++;
                            continue;
                        }
                        Position p = new Position(code, ZoneType.STORAGE, PositionState.FREE,
                                aisleCode, r, c, l);
                        positionService.addPosition(p);
                        generated++;
                    }
                }
            }
        }

        Map<String, Object> res = ok();
        res.put("generated", generated);
        res.put("skipped", skipped);
        res.put("total", generated + skipped);
        res.put("message", "成功生成 " + generated + " 条，跳过已存在 " + skipped + " 条");
        return res;
    }

    // ============ 新增单条 ============

    /** 校验库区编码合法（数据库动态注册 OR 标准枚举均可） */
    private boolean isValidZoneCode(String zoneCode) {
        return zoneTypeConfigService.isValidZone(zoneCode) || ZoneType.tryFromCode(zoneCode) != null;
    }

    public Map<String, Object> createLocation(Map<String, Object> body) {
        String code = str(body.get("locationCode"), "").trim();
        if (code.isEmpty()) return fail("库位编码不能为空");
        String zoneCode = str(body.get("zoneType"), "STORAGE");
        if (!isValidZoneCode(zoneCode)) {
            return fail("未知区域编码: " + zoneCode);
        }
        PositionState state = parseState(str(body.get("state"), "FREE"));
        String aisleCode = str(body.get("aisleCode"), "").trim();
        int row = intOf(body.get("rowNo"), 1);
        int col = intOf(body.get("columnNo"), 1);
        int layer = intOf(body.get("layerNo"), 1);
        if (aisleCode.isEmpty()) aisleCode = "A" + pad(row, 2);

        if (positionService.getPosition(code) != null) {
            return fail("库位编码已存在: " + code);
        }
        positionService.addPosition(new Position(code, zoneCode, state, aisleCode, row, col, layer));
        return ok("已新增库位 " + code);
    }

    // ============ 修改单条 ============

    public Map<String, Object> updateLocation(String code, Map<String, Object> body) {
        Position existing = positionService.getPosition(code);
        if (existing == null) return fail("库位不存在: " + code);
        if (existing.getState() == PositionState.LOCKED) {
            return fail("库位处于锁定状态，禁止修改: " + code);
        }

        String zoneCode = body.containsKey("zoneType")
                ? str(body.get("zoneType"), existing.getZoneCode())
                : existing.getZoneCode();
        // 校验库区编码（支持数据库动态注册的自定义库区 + 标准枚举兜底）
        if (!isValidZoneCode(zoneCode)) {
            return fail("未知区域编码: " + zoneCode);
        }
        PositionState state = body.containsKey("state")
                ? parseState(str(body.get("state"), existing.getState().name()))
                : existing.getState();
        String aisleCode = body.containsKey("aisleCode")
                ? str(body.get("aisleCode"), existing.getAisleCode()) : existing.getAisleCode();
        int row = body.containsKey("rowNo") ? intOf(body.get("rowNo"), existing.getRowNo()) : existing.getRowNo();
        int col = body.containsKey("columnNo") ? intOf(body.get("columnNo"), existing.getColumnNo()) : existing.getColumnNo();
        int layer = body.containsKey("layerNo") ? intOf(body.get("layerNo"), existing.getLayerNo()) : existing.getLayerNo();

        positionService.replacePosition(code, new Position(code, zoneCode, state, aisleCode, row, col, layer));
        return ok("已更新库位 " + code);
    }

    // ============ 删除单条 ============

    public Map<String, Object> deleteLocation(String code) {
        Position existing = positionService.getPosition(code);
        if (existing == null) return fail("库位不存在: " + code);
        if (existing.getState() == PositionState.LOCKED) {
            return fail("库位处于锁定状态，禁止删除: " + code);
        }
        positionService.removePosition(code);
        return ok("已删除库位 " + code);
    }

    // ============ 工具方法 ============

    private static String pad(int n, int width) {
        if (width <= 0) return String.valueOf(n);
        String s = String.valueOf(n);
        while (s.length() < width) s = "0" + s;
        return s;
    }

    private static int intOf(Object v, int def) {
        if (v == null) return def;
        if (v instanceof Number) return ((Number) v).intValue();
        try {
            return Integer.parseInt(String.valueOf(v).trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static String str(Object v, String def) {
        if (v == null) return def;
        String s = v.toString().trim();
        return s.isEmpty() ? def : s;
    }

    private static PositionState parseState(String s) {
        try {
            return PositionState.valueOf(s);
        } catch (Exception e) {
            return PositionState.FREE;
        }
    }

    private static Map<String, Object> ok() {
        Map<String, Object> m = new HashMap<>();
        m.put("success", true);
        return m;
    }

    private static Map<String, Object> ok(String msg) {
        Map<String, Object> m = ok();
        m.put("message", msg);
        return m;
    }

    private static Map<String, Object> fail(String msg) {
        Map<String, Object> m = new HashMap<>();
        m.put("success", false);
        m.put("message", msg);
        return m;
    }
}
