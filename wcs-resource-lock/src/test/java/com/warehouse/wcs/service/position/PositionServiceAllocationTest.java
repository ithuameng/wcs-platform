package com.warehouse.wcs.service.position;

import com.warehouse.wcs.mapper.LocationMapper;
import com.warehouse.wcs.mapper.TaskStepMapper;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * PositionService 检索分配族与 WMS 绑定流单测（mock 掉 DB Mapper，仅测内存逻辑）。
 *
 * 覆盖此前完全缺失的货位分配核心路径：
 *  - findAndLock 家族：基础锁定 / 排除列表 / 巷道过滤 / 同排优先 / 精确排 /
 *                      指定编码 / 最近巷道双向扩散 / 编码升降序
 *  - WMS 绑定/解绑：bindRack / bindPallet / unbindPallet / unbindRack 的状态机
 *  - 区域维护：updateZoneType（LOCKED 拒绝、区域-状态合法性、自定义库区）
 *  - 全量初始化：initializeAllPositions（出库空架缓存区固定 HAS_RACK，其余 FREE）
 */
class PositionServiceAllocationTest {

    private PositionService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        LocationMapper locMapper = mock(LocationMapper.class);
        TaskStepMapper stepMapper = mock(TaskStepMapper.class);
        service = new PositionService(locMapper, stepMapper);
    }

    @SuppressWarnings("unchecked")
    private void inject(Position... positions) throws Exception {
        Field f = PositionService.class.getDeclaredField("positionMap");
        f.setAccessible(true);
        Map<String, Position> map = (Map<String, Position>) f.get(service);
        for (Position p : positions) {
            map.put(p.getPositionCode(), p);
        }
    }

    private Position pos(String code, ZoneType zone, PositionState state, String aisle, Integer row) {
        return new Position(code, zone, state, aisle, row, 1, 1);
    }

    // ==================== findAndLock 基础 ====================

    @Test
    void findAndLock_locksMatchingPosition() throws Exception {
        Position p = pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1);
        inject(p);

        Position locked = service.findAndLock(ZoneType.STORAGE, PositionState.FREE, "T1");

        assertThat(locked).isEqualTo(p);
        assertThat(p.getState()).isEqualTo(PositionState.LOCKED);
        assertThat(p.getLockedByTask()).isEqualTo("T1");
        assertThat(p.getPreLockState()).isEqualTo(PositionState.FREE);
    }

    @Test
    void findAndLock_stateMismatch_returnsNull() throws Exception {
        inject(pos("S1", ZoneType.STORAGE, PositionState.HAS_RACK_GOODS, "A", 1));

        Position locked = service.findAndLock(ZoneType.STORAGE, PositionState.FREE, "T1");

        assertThat(locked).isNull();
    }

    @Test
    void findAndLock_noMatchInZone_returnsNull() throws Exception {
        inject(pos("D1", ZoneType.DOCK, PositionState.FREE, "A", 1));

        assertThat(service.findAndLock(ZoneType.STORAGE, PositionState.FREE, "T1")).isNull();
    }

    @Test
    void findAndLock_nullZoneOrState_returnsNull() throws Exception {
        inject(pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1));

        assertThat(service.findAndLock(null, PositionState.FREE, "T1")).isNull();
        assertThat(service.findAndLock(ZoneType.STORAGE, null, "T1")).isNull();
    }

    @Test
    void findAndLock_skipsPositionLockedBySameTask() throws Exception {
        Position p = pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1);
        p.casLock(PositionState.FREE, "T1");
        inject(p);

        // 已被本任务预锁的位置不参与再分配，无其他可用位 → null
        assertThat(service.findAndLock(ZoneType.STORAGE, PositionState.FREE, "T1")).isNull();
        assertThat(p.getLockedByTask()).isEqualTo("T1");
    }

    @Test
    void findAndLock_skipsLockedByOtherTask_andFallsThrough() throws Exception {
        Position other = pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1);
        other.casLock(PositionState.FREE, "OTHER");
        Position free = pos("S2", ZoneType.STORAGE, PositionState.FREE, "A", 1);
        inject(other, free);

        Position locked = service.findAndLock(ZoneType.STORAGE, PositionState.FREE, "T1");

        assertThat(locked).isEqualTo(free);
        assertThat(other.getLockedByTask()).isEqualTo("OTHER");
    }

    // ==================== 排除列表 ====================

    @Test
    void findAndLockExcluding_skipsExcludedCodes() throws Exception {
        inject(pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1),
                pos("S2", ZoneType.STORAGE, PositionState.FREE, "A", 1));

        Position locked = service.findAndLockExcluding(ZoneType.STORAGE, PositionState.FREE,
                "T1", new LinkedHashSet<>(Arrays.asList("S1")));

        assertThat(locked.getPositionCode()).isEqualTo("S2");
    }

    @Test
    void findAndLockExcluding_allExcluded_returnsNull() throws Exception {
        inject(pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1));

        Position locked = service.findAndLockExcluding(ZoneType.STORAGE, PositionState.FREE,
                "T1", new LinkedHashSet<>(Arrays.asList("S1")));

        assertThat(locked).isNull();
    }

    @Test
    void findAndLockExcluding_nullExcludes_locksNormally() throws Exception {
        Position p = pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1);
        inject(p);

        assertThat(service.findAndLockExcluding(ZoneType.STORAGE, PositionState.FREE, "T1", null))
                .isEqualTo(p);
    }

    // ==================== 巷道过滤 ====================

    @Test
    void findAndLock_withAisle_filtersByAisle() throws Exception {
        Position inAisle = pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1);
        Position otherAisle = pos("S2", ZoneType.STORAGE, PositionState.FREE, "B", 1);
        inject(inAisle, otherAisle);

        Position locked = service.findAndLock(ZoneType.STORAGE, PositionState.FREE, "T1", "B");

        assertThat(locked).isEqualTo(otherAisle);
        assertThat(inAisle.getState()).isEqualTo(PositionState.FREE);
    }

    @Test
    void findAndLock_withAisle_nullAisleCode_noFilter() throws Exception {
        Position a = pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1);
        Position b = pos("S2", ZoneType.STORAGE, PositionState.FREE, "B", 1);
        inject(a, b);

        Position locked = service.findAndLockExcluding(ZoneType.STORAGE, PositionState.FREE,
                "T1", null, null);

        assertThat(locked).isNotNull();
    }

    @Test
    void findAndLock_withAisle_noMatchInAisle_returnsNull() throws Exception {
        inject(pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1));

        assertThat(service.findAndLock(ZoneType.STORAGE, PositionState.FREE, "T1", "Z")).isNull();
    }

    // ==================== 同排优先（findAndLockByAisleAndRow） ====================

    @Test
    void findAndLockByAisleAndRow_prefersSameRow() throws Exception {
        inject(pos("S1", ZoneType.DOCK, PositionState.FREE, "A", 1),
                pos("S2", ZoneType.DOCK, PositionState.FREE, "A", 2),
                pos("S3", ZoneType.DOCK, PositionState.FREE, "A", 1));

        Position locked = service.findAndLockByAisleAndRow(ZoneType.DOCK, PositionState.FREE,
                "T1", "A", 1, null);

        assertThat(locked.getRowNo()).isEqualTo(1);
    }

    @Test
    void findAndLockByAisleAndRow_fallsBackToOtherRow() throws Exception {
        inject(pos("S1", ZoneType.DOCK, PositionState.HAS_RACK, "A", 1),
                pos("S2", ZoneType.DOCK, PositionState.FREE, "A", 2));

        Position locked = service.findAndLockByAisleAndRow(ZoneType.DOCK, PositionState.FREE,
                "T1", "A", 1, null);

        assertThat(locked.getPositionCode()).isEqualTo("S2");
    }

    @Test
    void findAndLockByAisleAndRow_respectsExcludesInBothRounds() throws Exception {
        inject(pos("S1", ZoneType.DOCK, PositionState.FREE, "A", 1),
                pos("S2", ZoneType.DOCK, PositionState.FREE, "A", 2));

        Position locked = service.findAndLockByAisleAndRow(ZoneType.DOCK, PositionState.FREE,
                "T1", "A", 1, new LinkedHashSet<>(Arrays.asList("S1", "S2")));

        assertThat(locked).isNull();
    }

    // ==================== 精确排（findAndLockExactRow） ====================

    @Test
    void findAndLockExactRow_onlyExactRow_noCrossRowFallback() throws Exception {
        inject(pos("S1", ZoneType.DOCK, PositionState.FREE, "A", 2));

        Position locked = service.findAndLockExactRow(ZoneType.DOCK, PositionState.FREE,
                "T1", "A", 1, null);

        assertThat(locked).isNull();
    }

    @Test
    void findAndLockExactRow_matchesExactRow() throws Exception {
        Position p = pos("S1", ZoneType.DOCK, PositionState.FREE, "A", 1);
        inject(p);

        Position locked = service.findAndLockExactRow(ZoneType.DOCK, PositionState.FREE,
                "T1", "A", 1, null);

        assertThat(locked).isEqualTo(p);
    }

    // ==================== 指定编码（findAndLockInDesignatedCodes） ====================

    @Test
    void findAndLockInDesignatedCodes_picksFirstAvailableInOrder() throws Exception {
        inject(pos("D1", ZoneType.DOCK, PositionState.HAS_RACK, "A", 1),
                pos("D2", ZoneType.DOCK, PositionState.FREE, "A", 1),
                pos("D3", ZoneType.DOCK, PositionState.FREE, "A", 1));

        Set<String> designated = new LinkedHashSet<>(Arrays.asList("D1", "D2", "D3"));
        Position locked = service.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.FREE,
                "T1", designated);

        // D1 状态不符 → 跳过，命中 D2
        assertThat(locked.getPositionCode()).isEqualTo("D2");
    }

    @Test
    void findAndLockInDesignatedCodes_nonExistentOrWrongZone_skipped() throws Exception {
        inject(pos("D2", ZoneType.STORAGE, PositionState.FREE, "A", 1));

        Set<String> designated = new LinkedHashSet<>(Arrays.asList("NO_SUCH", "D2"));
        Position locked = service.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.FREE,
                "T1", designated);

        assertThat(locked).isNull();
    }

    @Test
    void findAndLockInDesignatedCodes_emptyOrNull_returnsNull() throws Exception {
        inject(pos("D1", ZoneType.DOCK, PositionState.FREE, "A", 1));

        assertThat(service.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.FREE, "T1", null))
                .isNull();
        assertThat(service.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.FREE, "T1",
                new LinkedHashSet<>())).isNull();
    }

    // ==================== 最近巷道（findAndLockInNearestAisle） ====================

    @Test
    void findAndLockInNearestAisle_searchesLeftFirst_thenRight() throws Exception {
        // 目标巷道 B 存在（但该巷道无 FREE 位，仅作锚点）
        inject(pos("S0", ZoneType.STORAGE, PositionState.HAS_RACK_GOODS, "B", 1),
                pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1),
                pos("S2", ZoneType.STORAGE, PositionState.FREE, "C", 1));

        // 目标巷道 B：偏移1 左侧 A 命中（优先于右侧 C）
        Position locked = service.findAndLockInNearestAisle(ZoneType.STORAGE, PositionState.FREE,
                "B", "T1", null);
        assertThat(locked.getAisleCode()).isEqualTo("A");

        // A 已被锁 → 偏移1 右侧 C 命中
        Position locked2 = service.findAndLockInNearestAisle(ZoneType.STORAGE, PositionState.FREE,
                "B", "T2", null);
        assertThat(locked2.getAisleCode()).isEqualTo("C");
    }

    @Test
    void findAndLockInNearestAisle_doesNotSearchTargetAisleItself() throws Exception {
        inject(pos("S1", ZoneType.STORAGE, PositionState.FREE, "B", 1));

        // 只有目标巷道 B 有匹配，邻居巷道无 → null
        assertThat(service.findAndLockInNearestAisle(ZoneType.STORAGE, PositionState.FREE,
                "B", "T1", null)).isNull();
    }

    @Test
    void findAndLockInNearestAisle_unknownTargetAisle_returnsNull() throws Exception {
        inject(pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1));

        assertThat(service.findAndLockInNearestAisle(ZoneType.STORAGE, PositionState.FREE,
                "Z", "T1", null)).isNull();
    }

    // ==================== 编码排序（升降序） ====================

    @Test
    void findAndLockByCodeAscending_locksSmallestCode() throws Exception {
        inject(pos("S3", ZoneType.OUTBOUND_BUFFER, PositionState.FREE, "A", 1),
                pos("S1", ZoneType.OUTBOUND_BUFFER, PositionState.FREE, "A", 1),
                pos("S2", ZoneType.OUTBOUND_BUFFER, PositionState.FREE, "A", 1));

        Position locked = service.findAndLockByCodeAscending(ZoneType.OUTBOUND_BUFFER,
                PositionState.FREE, "T1", null);

        assertThat(locked.getPositionCode()).isEqualTo("S1");
    }

    @Test
    void findAndLockByCodeAscending_respectsExcludes() throws Exception {
        inject(pos("S1", ZoneType.OUTBOUND_BUFFER, PositionState.FREE, "A", 1),
                pos("S2", ZoneType.OUTBOUND_BUFFER, PositionState.FREE, "A", 1));

        Position locked = service.findAndLockByCodeAscending(ZoneType.OUTBOUND_BUFFER,
                PositionState.FREE, "T1", new LinkedHashSet<>(Arrays.asList("S1")));

        assertThat(locked.getPositionCode()).isEqualTo("S2");
    }

    @Test
    void findAndLockByCodeDescending_prefersFarthestAisleAndLargestCode() throws Exception {
        inject(pos("S1", ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK, "A", 1),
                pos("S2", ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK, "B", 1),
                pos("S3", ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK, "C", 1));

        // 巷道降序 C → B → A，取最远巷道
        Position locked = service.findAndLockByCodeDescending(ZoneType.OUTBOUND_BUFFER,
                PositionState.HAS_RACK, "T1", null);
        assertThat(locked.getPositionCode()).isEqualTo("S3");
    }

    @Test
    void findAndLockByCodeDescending_sameAisleLargestCodeFirst() throws Exception {
        inject(pos("S1", ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK, "B", 1),
                pos("S2", ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK, "B", 1));

        Position locked = service.findAndLockByCodeDescending(ZoneType.OUTBOUND_BUFFER,
                PositionState.HAS_RACK, "T1", null);

        assertThat(locked.getPositionCode()).isEqualTo("S2");
    }

    // ==================== WMS 绑定 / 解绑 ====================

    @Test
    void bindRack_freeBecomesHasRack() throws Exception {
        // OUTBOUND_BUFFER 允许 HAS_RACK（STORAGE 区禁止 HAS_RACK，不适用于空架绑定）
        Position p = pos("S1", ZoneType.OUTBOUND_BUFFER, PositionState.FREE, "A", 1);
        inject(p);

        Position bound = service.bindRack("S1");

        assertThat(bound).isEqualTo(p);
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK);
    }

    @Test
    void bindRack_nonFreeState_returnsNull() throws Exception {
        Position p = pos("S1", ZoneType.STORAGE, PositionState.HAS_RACK, "A", 1);
        inject(p);

        assertThat(service.bindRack("S1")).isNull();
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK);
    }

    @Test
    void bindRack_nonExistent_returnsNull() {
        assertThat(service.bindRack("NO_SUCH")).isNull();
    }

    @Test
    void bindPallet_bindsAndRecordsPalletCode() throws Exception {
        Position p = pos("S1", ZoneType.STORAGE, PositionState.HAS_RACK, "A", 1);
        inject(p);

        Position bound = service.bindPallet("S1", "P001");

        assertThat(bound).isEqualTo(p);
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(p.getPalletCode()).isEqualTo("P001");
    }

    @Test
    void bindPallet_wrongState_returnsNull() throws Exception {
        Position p = pos("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1);
        inject(p);

        assertThat(service.bindPallet("S1", "P001")).isNull();
    }

    @Test
    void bindPallet_emptyOrNullPallet_returnsNull() throws Exception {
        Position p = pos("S1", ZoneType.STORAGE, PositionState.HAS_RACK, "A", 1);
        inject(p);

        assertThat(service.bindPallet("S1", null)).isNull();
        assertThat(service.bindPallet("S1", "")).isNull();
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK);
    }

    @Test
    void unbindPallet_matchingPallet_releasesToHasRack() throws Exception {
        // DOCK 允许 HAS_RACK（STORAGE 区禁止 HAS_RACK，托盘解绑后状态在 DOCK 合法）
        Position p = pos("S1", ZoneType.DOCK, PositionState.HAS_RACK_GOODS, "A", 1);
        p.setPalletCode("P001");
        inject(p);

        Position unbound = service.unbindPallet("S1", "P001");

        assertThat(unbound).isEqualTo(p);
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK);
        assertThat(p.getPalletCode()).isNull();
    }

    @Test
    void unbindPallet_mismatchedPallet_returnsNull() throws Exception {
        Position p = pos("S1", ZoneType.STORAGE, PositionState.HAS_RACK_GOODS, "A", 1);
        p.setPalletCode("P001");
        inject(p);

        assertThat(service.unbindPallet("S1", "P999")).isNull();
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(p.getPalletCode()).isEqualTo("P001");
    }

    @Test
    void unbindPallet_nullPalletCode_allowedWhenEmpty() throws Exception {
        // 仓位当前无托盘码，null 校验通过（无托盘码可清）；DOCK 允许 HAS_RACK
        Position emptyPallet = pos("S2", ZoneType.DOCK, PositionState.HAS_RACK_GOODS, "A", 1);
        inject(emptyPallet);

        Position unbound = service.unbindPallet("S2", null);
        assertThat(unbound).isEqualTo(emptyPallet);
        assertThat(emptyPallet.getState()).isEqualTo(PositionState.HAS_RACK);
    }

    @Test
    void unbindRack_hasRackBecomesFree() throws Exception {
        Position p = pos("S1", ZoneType.STORAGE, PositionState.HAS_RACK, "A", 1);
        inject(p);

        Position unbound = service.unbindRack("S1");

        assertThat(unbound).isEqualTo(p);
        assertThat(p.getState()).isEqualTo(PositionState.FREE);
    }

    @Test
    void unbindRack_wrongState_returnsNull() throws Exception {
        Position p = pos("S1", ZoneType.STORAGE, PositionState.HAS_RACK_GOODS, "A", 1);
        inject(p);

        assertThat(service.unbindRack("S1")).isNull();
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK_GOODS);
    }

    // ==================== 区域维护（updateZoneType） ====================

    @Test
    void updateZoneType_validTransition_succeeds() throws Exception {
        Position p = pos("S1", ZoneType.INBOUND_BUFFER, PositionState.FREE, "A", 1);
        inject(p);

        assertThat(service.updateZoneType("S1", ZoneType.STORAGE)).isTrue();
        assertThat(p.getZoneType()).isEqualTo(ZoneType.STORAGE);
    }

    @Test
    void updateZoneType_lockedPosition_rejected() throws Exception {
        Position p = pos("S1", ZoneType.INBOUND_BUFFER, PositionState.FREE, "A", 1);
        p.casLock(PositionState.FREE, "T1");
        inject(p);

        assertThat(service.updateZoneType("S1", ZoneType.STORAGE)).isFalse();
        assertThat(p.getZoneType()).isEqualTo(ZoneType.INBOUND_BUFFER);
        assertThat(p.getState()).isEqualTo(PositionState.LOCKED);
    }

    @Test
    void updateZoneType_invalidStateForNewZone_rejected() throws Exception {
        // STORAGE 禁止 HAS_RACK，应拒绝
        Position p = pos("S1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK, "A", 1);
        inject(p);

        assertThat(service.updateZoneType("S1", ZoneType.STORAGE)).isFalse();
        assertThat(p.getZoneType()).isEqualTo(ZoneType.INBOUND_BUFFER);

        // STORAGE 允许 HAS_RACK_GOODS，应成功
        Position p2 = pos("S2", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS, "A", 1);
        inject(p2);
        assertThat(service.updateZoneType("S2", ZoneType.STORAGE)).isTrue();
    }

    @Test
    void updateZoneType_nonExistent_returnsFalse() {
        assertThat(service.updateZoneType("NO_SUCH", ZoneType.STORAGE)).isFalse();
    }

    @Test
    void updateZoneType_stringVersion_customZoneCode() throws Exception {
        Position p = pos("S1", ZoneType.INBOUND_BUFFER, PositionState.FREE, "A", 1);
        inject(p);

        // 自定义库区编码（枚举不存在）→ 直接放行
        assertThat(service.updateZoneType("S1", "test2")).isTrue();
        assertThat(p.getZoneCode()).isEqualTo("test2");
        assertThat(p.getZoneType()).isNull();
    }

    @Test
    void updateZoneType_stringVersion_knownEnumValidated() throws Exception {
        // 枚举存在且状态非法 → 拒绝
        Position p = pos("S1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK, "A", 1);
        inject(p);

        assertThat(service.updateZoneType("S1", ZoneType.STORAGE.getCode())).isFalse();
        assertThat(p.getZoneCode()).isEqualTo("INBOUND_BUFFER");
    }

    @Test
    void updateZoneType_stringVersion_lockedRejected() throws Exception {
        Position p = pos("S1", ZoneType.INBOUND_BUFFER, PositionState.FREE, "A", 1);
        p.casLock(PositionState.FREE, "T1");
        inject(p);

        assertThat(service.updateZoneType("S1", "test2")).isFalse();
        assertThat(p.getZoneCode()).isEqualTo("INBOUND_BUFFER");
    }

    // ==================== 全量初始化（initializeAllPositions） ====================

    @Test
    void initializeAllPositions_resetsAllPositionsByZone() throws Exception {
        Position rackBuffer = pos("OB1", ZoneType.OUTBOUND_RACK_BUFFER, PositionState.HAS_RACK_GOODS, "A", 1);
        rackBuffer.setPalletCode("P001");
        Position storage = pos("ST1", ZoneType.STORAGE, PositionState.HAS_RACK_GOODS, "A", 1);
        storage.setPalletCode("P002");
        Position dock = pos("D1", ZoneType.DOCK, PositionState.FREE, "A", 1);
        dock.casLock(PositionState.FREE, "T1");
        inject(rackBuffer, storage, dock);

        int count = service.initializeAllPositions();

        assertThat(count).isEqualTo(3);
        // 出库空架缓存区固定为空架，托盘码清除
        assertThat(rackBuffer.getState()).isEqualTo(PositionState.HAS_RACK);
        assertThat(rackBuffer.getPalletCode()).isNull();
        // 其余区域重置为 FREE，锁清除
        assertThat(storage.getState()).isEqualTo(PositionState.FREE);
        assertThat(storage.getPalletCode()).isNull();
        assertThat(dock.getState()).isEqualTo(PositionState.FREE);
        assertThat(dock.getLockedByTask()).isNull();
    }

    @Test
    void initializeAllPositions_emptyMap_returnsZero() {
        assertThat(service.initializeAllPositions()).isEqualTo(0);
    }
}
