package com.warehouse.wcs.service.asset;

import com.warehouse.wcs.entity.AssetEntity;
import com.warehouse.wcs.entity.AssetTypeEntity;
import com.warehouse.wcs.mapper.AssetMapper;
import com.warehouse.wcs.mapper.AssetTypeMapper;
import com.warehouse.wcs.model.AssetStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 载具台账服务单测（P4-4）。
 *
 * <p>DB 用 Mockito 替身，只验证服务自身语义：被动同步是否幂等/不误清位置、
 * 丢失标记是否不被自动翻转、任务释放是否只清占用、统计口径是否正确、删除守卫是否生效。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssetServiceTest {

    @Mock
    private AssetMapper assetMapper;

    @Mock
    private AssetTypeMapper assetTypeMapper;

    private AssetService service;

    @BeforeEach
    void setUp() {
        service = new AssetService(assetMapper, assetTypeMapper);
    }

    private static AssetEntity asset(String code, String status, String position, String zone, String taskNo) {
        AssetEntity a = new AssetEntity();
        a.setId(1L);
        a.setAssetCode(code);
        a.setStatus(status);
        a.setPositionCode(position);
        a.setZoneCode(zone);
        a.setBindTaskNo(taskNo);
        return a;
    }

    // ==================== 被动同步 ====================

    @Test
    @DisplayName("库位绑定新载具：台账缺行时自动登记并落到该库位")
    void applyPalletBinding_autoRegistersAsset() {
        when(assetMapper.selectList(any())).thenReturn(Collections.emptyList());

        service.applyPalletBinding("P1", "Z1", null, "TPL-1");

        ArgumentCaptor<AssetEntity> captor = ArgumentCaptor.forClass(AssetEntity.class);
        verify(assetMapper).insert(captor.capture());
        AssetEntity inserted = captor.getValue();
        assertThat(inserted.getAssetCode()).isEqualTo("TPL-1");
        assertThat(inserted.getPositionCode()).isEqualTo("P1");
        assertThat(inserted.getZoneCode()).isEqualTo("Z1");
        assertThat(inserted.getStatus()).isEqualTo(AssetStatus.IDLE.name());
    }

    @Test
    @DisplayName("库位换载具：新码落到该库位，旧码仅在仍挂该库位时解绑")
    void applyPalletBinding_movesOldAssetOut() {
        AssetEntity incoming = asset("NEW", AssetStatus.IDLE.name(), "P9", "Z9", null);
        AssetEntity outgoing = asset("OLD", AssetStatus.IDLE.name(), "P1", "Z1", null);
        when(assetMapper.selectList(any())).thenReturn(Collections.singletonList(incoming))
                .thenReturn(Collections.singletonList(outgoing));

        service.applyPalletBinding("P1", "Z1", "OLD", "NEW");

        ArgumentCaptor<AssetEntity> captor = ArgumentCaptor.forClass(AssetEntity.class);
        verify(assetMapper, times(2)).updateById(captor.capture());
        List<AssetEntity> updated = captor.getAllValues();
        assertThat(updated.get(0).getAssetCode()).isEqualTo("NEW");
        assertThat(updated.get(0).getPositionCode()).isEqualTo("P1");
        assertThat(updated.get(1).getAssetCode()).isEqualTo("OLD");
        assertThat(updated.get(1).getPositionCode()).isNull();
    }

    @Test
    @DisplayName("旧载具已被移到别处：不误清其位置")
    void applyPalletBinding_doesNotClearAssetMovedElsewhere() {
        AssetEntity incoming = asset("NEW", AssetStatus.IDLE.name(), null, null, null);
        AssetEntity outgoing = asset("OLD", AssetStatus.IDLE.name(), "P8", "Z8", null);
        when(assetMapper.selectList(any())).thenReturn(Collections.singletonList(incoming))
                .thenReturn(Collections.singletonList(outgoing));

        service.applyPalletBinding("P1", "Z1", "OLD", "NEW");

        ArgumentCaptor<AssetEntity> captor = ArgumentCaptor.forClass(AssetEntity.class);
        verify(assetMapper, times(1)).updateById(captor.capture());
        assertThat(captor.getValue().getAssetCode()).isEqualTo("NEW");
    }

    @Test
    @DisplayName("丢失标记不被库位绑定自动翻转")
    void applyPalletBinding_keepsMissingStatus() {
        AssetEntity missing = asset("TPL-9", AssetStatus.MISSING.name(), null, null, null);
        when(assetMapper.selectList(any())).thenReturn(Collections.singletonList(missing));

        service.applyPalletBinding("P2", "Z1", null, "TPL-9");

        ArgumentCaptor<AssetEntity> captor = ArgumentCaptor.forClass(AssetEntity.class);
        verify(assetMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(AssetStatus.MISSING.name());
        assertThat(captor.getValue().getPositionCode()).isEqualTo("P2");
    }

    // ==================== 任务占用 / 释放 ====================

    @Test
    @DisplayName("任务占用：台账无该载具时自动登记为 IN_USE")
    void occupy_autoRegistersInUse() {
        when(assetMapper.selectList(any())).thenReturn(Collections.emptyList());

        service.occupy("T1", "TPL-1");

        ArgumentCaptor<AssetEntity> captor = ArgumentCaptor.forClass(AssetEntity.class);
        verify(assetMapper).insert(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(AssetStatus.IN_USE.name());
        assertThat(captor.getValue().getBindTaskNo()).isEqualTo("T1");
    }

    @Test
    @DisplayName("任务释放：清空占用任务号并回归 IDLE，不触碰位置")
    void releaseByTask_clearsOccupationOnly() {
        AssetEntity a1 = asset("TPL-1", AssetStatus.IN_USE.name(), "P1", "Z1", "T1");
        AssetEntity a2 = asset("TPL-2", AssetStatus.IN_USE.name(), null, null, "T1");
        when(assetMapper.selectList(any())).thenReturn(Arrays.asList(a1, a2));

        int released = service.releaseByTask("T1");

        assertThat(released).isEqualTo(2);
        ArgumentCaptor<AssetEntity> captor = ArgumentCaptor.forClass(AssetEntity.class);
        verify(assetMapper, times(2)).updateById(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(a -> {
            assertThat(a.getBindTaskNo()).isNull();
            assertThat(a.getStatus()).isEqualTo(AssetStatus.IDLE.name());
        });
        assertThat(a1.getPositionCode()).isEqualTo("P1");
    }

    @Test
    @DisplayName("任务释放：参数为空时直接返回 0，不查库")
    void releaseByTask_blankTaskNo() {
        assertThat(service.releaseByTask(" ")).isZero();
        verify(assetMapper, never()).selectList(any());
    }

    // ==================== 统计 ====================

    @Test
    @DisplayName("统计：总量 + 按区域明细（未绑定区域归入\"(未绑定)\"）")
    void stats_aggregatesByZoneAndStatus() {
        when(assetMapper.selectList(any())).thenReturn(Arrays.asList(
                asset("A1", AssetStatus.IDLE.name(), "P1", "Z1", null),
                asset("A2", AssetStatus.IN_USE.name(), null, "Z1", "T1"),
                asset("A3", AssetStatus.MISSING.name(), "P3", "Z2", null),
                asset("A4", AssetStatus.IDLE.name(), null, null, null)));

        Map<String, Object> stats = service.stats();

        assertThat(stats.get("total")).isEqualTo(4);
        assertThat(stats.get("idle")).isEqualTo(2L);
        assertThat(stats.get("inUse")).isEqualTo(1L);
        assertThat(stats.get("missing")).isEqualTo(1L);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> byZone = (List<Map<String, Object>>) stats.get("byZone");
        assertThat(byZone).hasSize(3);
        assertThat(byZone).anySatisfy(row -> {
            if ("Z1".equals(row.get("zoneCode"))) {
                assertThat(row.get("total")).isEqualTo(2L);
                assertThat(row.get("idle")).isEqualTo(1L);
                assertThat(row.get("inUse")).isEqualTo(1L);
            }
        });
        assertThat(byZone).anySatisfy(row ->
                assertThat(row.get("zoneCode")).isEqualTo("(未绑定)"));
    }

    // ==================== 人工维护守卫 ====================

    @Test
    @DisplayName("删除守卫：在途或仍绑定库位的载具禁止删除")
    void delete_rejectsBusyAsset() {
        when(assetMapper.selectList(any()))
                .thenReturn(Collections.singletonList(asset("A1", AssetStatus.IN_USE.name(), null, null, "T1")))
                .thenReturn(Collections.singletonList(asset("A2", AssetStatus.IDLE.name(), "P1", "Z1", null)));

        assertThatThrownBy(() -> service.delete("A1")).hasMessageContaining("任务占用");
        assertThatThrownBy(() -> service.delete("A2")).hasMessageContaining("仍绑定库位");
        verify(assetMapper, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("登记守卫：重复编码与库位被占均拒绝")
    void create_validatesDuplicateCodeAndOccupiedPosition() {
        AssetEntity exist = asset("A1", AssetStatus.IDLE.name(), null, null, null);
        AssetEntity occupant = asset("A9", AssetStatus.IDLE.name(), "P1", "Z1", null);
        when(assetMapper.selectList(any()))
                .thenReturn(Collections.singletonList(exist))   // findByCode("A1") 命中
                .thenReturn(Collections.emptyList())            // findByCode("A2") 未命中
                .thenReturn(Collections.singletonList(occupant)); // findOccupant("P1")

        AssetEntity dup = new AssetEntity();
        dup.setAssetCode("A1");
        assertThatThrownBy(() -> service.create(dup)).hasMessageContaining("已存在");

        AssetEntity occupied = new AssetEntity();
        occupied.setAssetCode("A2");
        occupied.setPositionCode("P1");
        assertThatThrownBy(() -> service.create(occupied)).hasMessageContaining("已被其他载具占用");
        verify(assetMapper, never()).insert(any(AssetEntity.class));
    }

    // ==================== 类型字典 ====================

    @Test
    @DisplayName("类型删除守卫：仍被台账引用时拒绝")
    void deleteType_rejectsWhenReferenced() {
        AssetTypeEntity type = new AssetTypeEntity();
        type.setId(7L);
        type.setTypeCode("PALLET");
        when(assetTypeMapper.selectById(7L)).thenReturn(type);
        when(assetMapper.selectCount(any())).thenReturn(3L);

        assertThatThrownBy(() -> service.deleteType(7L)).hasMessageContaining("仍被 3 个载具使用");
        verify(assetTypeMapper, never()).deleteById(anyLong());
    }
}
