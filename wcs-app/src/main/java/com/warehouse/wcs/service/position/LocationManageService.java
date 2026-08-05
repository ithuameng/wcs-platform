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

    // ============ 批量生成（新版：分段模板 + 可省略任意维度） ============

    public Map<String, Object> batchGenerate(Map<String, Object> body) {
        GenParams gp = parseGenParams(body);
        if (!gp.valid) return gp.error;

        // disabled 的维度只取最小值遍历一次，避免编码重复
        int aStart = gp.aisleMin, aEnd = gp.aisleSeg.enabled ? gp.aisleMax : gp.aisleMin;
        int rStart = gp.rowMin, rEnd = gp.rowSeg.enabled ? gp.rowMax : gp.rowMin;
        int cStart = gp.colMin, cEnd = gp.colSeg.enabled ? gp.colMax : gp.colMin;
        int lStart = gp.layerMin, lEnd = gp.layerSeg.enabled ? gp.layerMax : gp.layerMin;

        int generated = 0, skipped = 0;
        for (int a = aStart; a <= aEnd; a++) {
            String aisleCode = gp.aisleSeg.prefix + pad(a, gp.aisleSeg.pad);
            for (int r = rStart; r <= rEnd; r++) {
                for (int c = cStart; c <= cEnd; c++) {
                    for (int l = lStart; l <= lEnd; l++) {
                        String code = buildCode(gp, a, r, c, l);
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

    /** 预览：只返回第一个生成的编码，不写入数据库 */
    public Map<String, Object> previewGenerate(Map<String, Object> body) {
        GenParams gp = parseGenParams(body);
        if (!gp.valid) return gp.error;
        String preview = buildCode(gp, gp.aisleMin, gp.rowMin, gp.colMin, gp.layerMin);
        Map<String, Object> res = ok();
        res.put("preview", preview);
        res.put("count", gp.count);
        res.put("message", "预计生成 " + gp.count + " 条");
        return res;
    }

    // ============ 生成参数解析与辅助 ============

    private static class GenSegment {
        boolean enabled = true;
        String prefix = "";
        int pad = 2;
    }

    private static class GenParams {
        boolean valid = true;
        Map<String, Object> error;
        String globalPrefix = "";
        String separator = "";
        String globalSuffix = "";
        GenSegment aisleSeg = new GenSegment();
        GenSegment rowSeg = new GenSegment();
        GenSegment colSeg = new GenSegment();
        GenSegment layerSeg = new GenSegment();
        int aisleMin = 1, aisleMax = 1;
        int rowMin = 1, rowMax = 1;
        int colMin = 1, colMax = 1;
        int layerMin = 1, layerMax = 1;
        long count = 0;
    }

    @SuppressWarnings("unchecked")
    private GenParams parseGenParams(Map<String, Object> body) {
        GenParams gp = new GenParams();
        gp.globalPrefix = str(body.get("globalPrefix"), "");
        gp.separator = str(body.get("separator"), "");
        gp.globalSuffix = str(body.get("globalSuffix"), "");

        Map<String, Object> segments = (Map<String, Object>) body.get("segments");
        if (segments != null) {
            parseSegment(segments.get("aisle"), gp.aisleSeg, true, "", 2);
            parseSegment(segments.get("row"), gp.rowSeg, true, "", 2);
            parseSegment(segments.get("col"), gp.colSeg, true, "", 2);
            parseSegment(segments.get("layer"), gp.layerSeg, true, "", 1);
        }

        Map<String, Object> range = (Map<String, Object>) body.get("range");
        if (range != null) {
            gp.aisleMin = intOf(range.get("aisleMin"), 1);
            gp.aisleMax = intOf(range.get("aisleMax"), 1);
            gp.rowMin = intOf(range.get("rowMin"), 1);
            gp.rowMax = intOf(range.get("rowMax"), 1);
            gp.colMin = intOf(range.get("colMin"), 1);
            gp.colMax = intOf(range.get("colMax"), 1);
            gp.layerMin = intOf(range.get("layerMin"), 1);
            gp.layerMax = intOf(range.get("layerMax"), 1);
        }

        if (gp.aisleMin > gp.aisleMax || gp.rowMin > gp.rowMax
                || gp.colMin > gp.colMax || gp.layerMin > gp.layerMax) {
            gp.valid = false;
            gp.error = fail("范围不合法：起始值必须 ≤ 结束值");
            return gp;
        }
        long aisleCnt = gp.aisleSeg.enabled ? (gp.aisleMax - gp.aisleMin + 1L) : 1L;
        long rowCnt   = gp.rowSeg.enabled   ? (gp.rowMax - gp.rowMin + 1L)     : 1L;
        long colCnt   = gp.colSeg.enabled   ? (gp.colMax - gp.colMin + 1L)     : 1L;
        long layerCnt = gp.layerSeg.enabled ? (gp.layerMax - gp.layerMin + 1L) : 1L;
        gp.count = aisleCnt * rowCnt * colCnt * layerCnt;
        if (gp.count > MAX_GENERATE) {
            gp.valid = false;
            gp.error = fail("生成数量过大（" + gp.count + "），已超过上限 " + MAX_GENERATE + "，请缩小范围");
            return gp;
        }
        return gp;
    }

    private void parseSegment(Object segObj, GenSegment seg, boolean defEnabled, String defPrefix, int defPad) {
        if (segObj instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) segObj;
            seg.enabled = bool(m.get("enabled"), defEnabled);
            seg.prefix = str(m.get("prefix"), defPrefix);
            seg.pad = intOf(m.get("pad"), defPad);
        }
    }

    private String buildCode(GenParams gp, int a, int r, int c, int l) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (gp.aisleSeg.enabled) parts.add(gp.aisleSeg.prefix + pad(a, gp.aisleSeg.pad));
        if (gp.rowSeg.enabled) parts.add(gp.rowSeg.prefix + pad(r, gp.rowSeg.pad));
        if (gp.colSeg.enabled) parts.add(gp.colSeg.prefix + pad(c, gp.colSeg.pad));
        if (gp.layerSeg.enabled) parts.add(gp.layerSeg.prefix + pad(l, gp.layerSeg.pad));
        String joined = String.join(gp.separator, parts);
        return gp.globalPrefix + joined + gp.globalSuffix;
    }

    private static boolean bool(Object v, boolean def) {
        if (v == null) return def;
        if (v instanceof Boolean) return (Boolean) v;
        return Boolean.parseBoolean(String.valueOf(v));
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

        if (body.containsKey("palletCode")) {
            String pallet = str(body.get("palletCode"), "").trim();
            if (!pallet.isEmpty()) {
                positionService.setPalletCode(code, pallet);
            }
        }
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

        // 托盘码：明确传了 palletCode 字段才更新（允许清空）
        if (body.containsKey("palletCode")) {
            String pallet = str(body.get("palletCode"), "").trim();
            positionService.setPalletCode(code, pallet.isEmpty() ? null : pallet);
        }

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
