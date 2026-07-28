package com.warehouse.wcs.controller;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.wms.WmsTaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * WmsController 测试（WMS REST 入口层，此前只测了 WmsTaskService 业务层，未测入口层）：
 *   - 必填字段校验（缺字段 / 空值 → IllegalArgumentException）
 *   - 4 个仓位绑定/解绑接口的状态流转与失败(null)抛 RuntimeException
 *   - 4 个任务接口正确转发到 WmsTaskService
 */
class WmsControllerTest {

    private PositionService positionService;
    private WmsTaskService wmsTaskService;
    private WmsController controller;

    @BeforeEach
    void setUp() {
        positionService = mock(PositionService.class);
        wmsTaskService = mock(WmsTaskService.class);
        controller = new WmsController(positionService, wmsTaskService);
    }

    // ==================== 参数校验 ====================

    @Test
    @DisplayName("缺必填字段 → 抛 IllegalArgumentException")
    void require_missingField() {
        Map<String, String> body = new LinkedHashMap<>();
        // 不放入 taskNo
        assertThatThrownBy(() -> controller.inboundTask(body))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("缺少必要字段");
    }

    @Test
    @DisplayName("必填字段为空字符串 → 抛 IllegalArgumentException")
    void require_emptyField() {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("taskNo", "");
        body.put("fromCode", "F1");
        body.put("toCode", "T1");
        assertThatThrownBy(() -> controller.inboundTask(body))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("缺少必要字段");
    }

    // ==================== 仓位绑定 ====================

    @Test
    @DisplayName("bindRack 成功 → 返回 success 且 currentState=HAS_RACK")
    void bindRack_success() {
        Position pos = new Position("P1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK, "A", 1, 1, 1);
        when(positionService.bindRack("P1")).thenReturn(pos);

        Map<String, Object> r = controller.bindRack(body("positionCode", "P1"));

        assertThat(r.get("success")).isEqualTo(true);
        assertThat(r.get("currentState")).isEqualTo("HAS_RACK");
        assertThat(r.get("positionCode")).isEqualTo("P1");
    }

    @Test
    @DisplayName("bindRack 仓位不存在/状态不符 → 抛 RuntimeException")
    void bindRack_failed() {
        when(positionService.bindRack("P_X")).thenReturn(null);
        assertThatThrownBy(() -> controller.bindRack(body("positionCode", "P_X")))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("绑定失败");
    }

    @Test
    @DisplayName("bindPallet 成功 → currentState=HAS_RACK_GOODS")
    void bindPallet_success() {
        Position pos = new Position("P2", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS, "A", 1, 1, 1);
        when(positionService.bindPallet("P2", "PLT1")).thenReturn(pos);

        Map<String, Object> r = controller.bindPallet(body("positionCode", "P2", "palletCode", "PLT1"));

        assertThat(r.get("success")).isEqualTo(true);
        assertThat(r.get("currentState")).isEqualTo("HAS_RACK_GOODS");
        assertThat(r.get("palletCode")).isEqualTo("PLT1");
    }

    @Test
    @DisplayName("bindPallet 缺 palletCode → 抛 IllegalArgumentException")
    void bindPallet_missingPallet() {
        Map<String, String> b = new LinkedHashMap<>();
        b.put("positionCode", "P2");
        assertThatThrownBy(() -> controller.bindPallet(b))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("缺少必要字段");
    }

    @Test
    @DisplayName("unbindRack 成功 → currentState=FREE")
    void unbindRack_success() {
        Position pos = new Position("P1", ZoneType.INBOUND_BUFFER, PositionState.FREE, "A", 1, 1, 1);
        when(positionService.unbindRack("P1")).thenReturn(pos);
        Map<String, Object> r = controller.unbindRack(body("positionCode", "P1"));
        assertThat(r.get("currentState")).isEqualTo("FREE");
    }

    @Test
    @DisplayName("unbindPallet 托盘不匹配 → 抛 RuntimeException")
    void unbindPallet_mismatch() {
        Position pos = new Position("P2", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS, "A", 1, 1, 1);
        pos.setPalletCode("PLT-OTHER");
        when(positionService.unbindPallet("P2", "PLT1")).thenReturn(null); // 不匹配返回 null

        Map<String, String> b = new LinkedHashMap<>();
        b.put("positionCode", "P2");
        b.put("palletCode", "PLT1");
        assertThatThrownBy(() -> controller.unbindPallet(b))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("解绑失败");
    }

    @Test
    @DisplayName("unbindPallet 可选 palletCode 为空时不报错（仅按仓位解绑）")
    void unbindPallet_optionalPallet() {
        Position pos = new Position("P2", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK, "A", 1, 1, 1);
        when(positionService.unbindPallet(eq("P2"), nullable(String.class))).thenReturn(pos);

        Map<String, String> b = new LinkedHashMap<>();
        b.put("positionCode", "P2");
        Map<String, Object> r = controller.unbindPallet(b);
        assertThat(r.get("currentState")).isEqualTo("HAS_RACK");
    }

    // ==================== 任务转发 ====================

    @Test
    @DisplayName("inboundTask 转发到 WmsTaskService.processInbound(带 maxHeight)")
    void inboundTask_delegates() {
        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("success", true);
        when(wmsTaskService.processInbound("T1", "F1", "T1", 3)).thenReturn(expected);

        Map<String, Object> r = controller.inboundTask(
                body("taskNo", "T1", "fromCode", "F1", "toCode", "T1", "maxHeight", "3"));
        assertThat(r).isSameAs(expected);
        verify(wmsTaskService).processInbound("T1", "F1", "T1", 3);
    }

    @Test
    @DisplayName("outboundTask 转发到 processOutbound")
    void outboundTask_delegates() {
        Map<String, Object> expected = new LinkedHashMap<>();
        when(wmsTaskService.processOutbound("T2", "F2")).thenReturn(expected);
        Map<String, Object> r = controller.outboundTask(body("taskNo", "T2", "fromCode", "F2"));
        assertThat(r).isSameAs(expected);
        verify(wmsTaskService).processOutbound("T2", "F2");
    }

    @Test
    @DisplayName("moveTask 转发到 processMove")
    void moveTask_delegates() {
        Map<String, Object> expected = new LinkedHashMap<>();
        when(wmsTaskService.processMove("T3", "F3", "T3", null)).thenReturn(expected);
        Map<String, Object> r = controller.moveTask(body("taskNo", "T3", "fromCode", "F3", "toCode", "T3"));
        assertThat(r).isSameAs(expected);
        verify(wmsTaskService).processMove("T3", "F3", "T3", null);
    }

    @Test
    @DisplayName("cancelTask 转发到 cancelTask")
    void cancelTask_delegates() {
        Map<String, Object> expected = new LinkedHashMap<>();
        when(wmsTaskService.cancelTask("T9")).thenReturn(expected);
        Map<String, Object> r = controller.cancelTask(body("taskNo", "T9"));
        assertThat(r).isSameAs(expected);
        verify(wmsTaskService).cancelTask("T9");
    }

    // ==================== 工具 ====================

    private static Map<String, String> body(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }
}
