package com.warehouse.wcs.service.pool;

import com.warehouse.wcs.spi.HotAisleProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * 活跃/静默通道管理器测试：取前 N、脏检查、热力加权、热更新。
 */
class ActiveChannelManagerTest {

    private List<Map.Entry<String, Integer>> counts(Object... kv) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>();
        for (int i = 0; i < kv.length; i += 2) {
            list.add(new AbstractMap.SimpleEntry<>((String) kv[i], (Integer) kv[i + 1]));
        }
        return list;
    }

    @Test
    @DisplayName("取前 N 个为活跃通道，其余为静默通道")
    void recalculate_topN() {
        HotAisleProvider router = mock(HotAisleProvider.class);
        when(router.isHotAisleEnabled()).thenReturn(false);
        ActiveChannelManager m = new ActiveChannelManager(2);
        m.setHotAisleProvider(router);

        List<String> active = m.recalculate(counts("A", 5, "B", 3, "C", 1));

        assertThat(active).containsExactly("A", "B");
        assertThat(m.getSilentChannels()).containsExactly("C");
        assertThat(m.isActive("A")).isTrue();
        assertThat(m.isActive("C")).isFalse();
    }

    @Test
    @DisplayName("空列表清空活跃状态")
    void recalculate_emptyClears() {
        HotAisleProvider router = mock(HotAisleProvider.class);
        when(router.isHotAisleEnabled()).thenReturn(false);
        ActiveChannelManager m = new ActiveChannelManager(3);
        m.setHotAisleProvider(router);
        m.recalculate(counts("A", 1));

        List<String> active = m.recalculate(Collections.emptyList());

        assertThat(active).isEmpty();
        assertThat(m.getActiveCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("过滤订单数为 0 的通道")
    void recalculate_filtersZero() {
        HotAisleProvider router = mock(HotAisleProvider.class);
        when(router.isHotAisleEnabled()).thenReturn(false);
        ActiveChannelManager m = new ActiveChannelManager(3);
        m.setHotAisleProvider(router);

        List<String> active = m.recalculate(counts("A", 2, "B", 0));

        assertThat(active).containsExactly("A");
    }

    @Test
    @DisplayName("脏检查：通道分布不变时返回同一活跃列表实例（不重算）")
    void recalculate_dirtyCheck() {
        HotAisleProvider router = mock(HotAisleProvider.class);
        when(router.isHotAisleEnabled()).thenReturn(false);
        ActiveChannelManager m = new ActiveChannelManager(2);
        m.setHotAisleProvider(router);

        List<String> first = m.recalculate(counts("A", 5, "B", 3));
        List<String> second = m.recalculate(counts("A", 5, "B", 3));

        assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("热力加权：热力巷道即使订单数少也被加权提升进入活跃通道前列")
    void recalculate_hotAisleBoost() {
        HotAisleProvider router = mock(HotAisleProvider.class);
        when(router.isHotAisleEnabled()).thenReturn(true);
        when(router.getHotAisleBoostFactor()).thenReturn(10);
        when(router.isHotAisle("HOT")).thenReturn(true);
        when(router.isHotAisle("A")).thenReturn(false);
        when(router.isHotAisle("B")).thenReturn(false);
        ActiveChannelManager m = new ActiveChannelManager(1);
        m.setHotAisleProvider(router);

        // HOT 订单数(2)*10=20 > A 订单数(5) → HOT 应排第一，成为唯一活跃通道
        List<String> active = m.recalculate(counts("A", 5, "B", 4, "HOT", 2));

        assertThat(active).containsExactly("HOT");
    }

    @Test
    @DisplayName("热更新最大活跃通道数 + reset 清空")
    void setMaxActiveChannels_andReset() {
        HotAisleProvider router = mock(HotAisleProvider.class);
        when(router.isHotAisleEnabled()).thenReturn(false);
        ActiveChannelManager m = new ActiveChannelManager(1);
        m.setHotAisleProvider(router);
        m.recalculate(counts("A", 5, "B", 3));
        assertThat(m.getActiveCount()).isEqualTo(1);

        m.setMaxActiveChannels(2);
        m.recalculate(counts("A", 5, "B", 3, "C", 2));
        assertThat(m.getActiveChannels()).containsExactly("A", "B");

        m.reset();
        assertThat(m.getActiveCount()).isEqualTo(0);
    }
}
