package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.model.StepKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 用户提供的两条信号联动出库策略改造为 RUNTIME_GUARD 后的可编译性验证。 */
class PlanGraphCompilerUserGraphsTest {

    @Test
    @DisplayName("改造后的串行信号联动出库：方向不满足 → 空分支被跳过，出库链路完整")
    void serialGraph() {
        String payload = "{\"graphCode\":\"signal_linked_outbound\",\"strategyName\":\"SignalLinkedOutbound\","
                + "\"displayName\":\"信号联动出库\",\"directionCode\":\"OUTBOUND\",\"description\":\"\","
                + "\"graphParams\":[],\"nodes\":["
                + "{\"nodeId\":\"slo_start\",\"nodeType\":\"START\",\"label\":\"任务触发\",\"position\":{\"x\":0,\"y\":0},\"params\":{}},"
                + "{\"nodeId\":\"slo_rguard\",\"nodeType\":\"RUNTIME_GUARD\",\"label\":\"仅出库方向\",\"position\":{\"x\":0,\"y\":100},\"params\":{\"onEvalError\":\"FAIL\",\"condition\":{\"logic\":\"AND\",\"rows\":[{\"field\":\"direction\",\"op\":\"eq\",\"value\":\"OUTBOUND\"}]}}},"
                + "{\"nodeId\":\"slo_move\",\"nodeType\":\"VEHICLE_MOVE\",\"label\":\"搬运\",\"position\":{\"x\":0,\"y\":200},\"params\":{\"vehicleClass\":\"CARRY\",\"fromPosition\":\"$source\",\"toPosition\":\"$target\",\"storageAisleCode\":\"$aisle\",\"expectFromState\":\"\",\"expectToState\":\"\",\"afterFromState\":\"FREE\",\"afterToState\":\"HAS_RACK_GOODS\",\"maxHeight\":\"\"}},"
                + "{\"nodeId\":\"slo_wait\",\"nodeType\":\"SIGNAL_WAIT\",\"label\":\"等待放行\",\"position\":{\"x\":0,\"y\":300},\"params\":{\"device\":\"SIM-PLC-01\",\"tag\":\"agvArrived\",\"expect\":\"1\",\"mode\":\"LEVEL\",\"fanout\":false,\"timeout\":\"PT1M\",\"onTimeout\":\"SUSPEND\"}},"
                + "{\"nodeId\":\"slo_write\",\"nodeType\":\"SIGNAL_WRITE\",\"label\":\"回写放行\",\"position\":{\"x\":0,\"y\":400},\"params\":{\"device\":\"SIM-PLC-01\",\"tag\":\"ready\",\"value\":\"1\",\"pulseMs\":500,\"verify\":true}},"
                + "{\"nodeId\":\"slo_join\",\"nodeType\":\"PARALLEL_JOIN\",\"label\":\"汇聚\",\"position\":{\"x\":0,\"y\":500},\"params\":{}},"
                + "{\"nodeId\":\"slo_end\",\"nodeType\":\"END\",\"label\":\"结束\",\"position\":{\"x\":0,\"y\":600},\"params\":{}}],"
                + "\"edges\":["
                + "{\"edgeId\":\"e1\",\"source\":\"slo_start\",\"target\":\"slo_rguard\",\"on\":\"always\"},"
                + "{\"edgeId\":\"e2\",\"source\":\"slo_rguard\",\"target\":\"slo_move\",\"on\":\"pass\"},"
                + "{\"edgeId\":\"e3\",\"source\":\"slo_rguard\",\"target\":\"slo_join\",\"on\":\"fail\"},"
                + "{\"edgeId\":\"e4\",\"source\":\"slo_move\",\"target\":\"slo_wait\",\"on\":\"always\"},"
                + "{\"edgeId\":\"e5\",\"source\":\"slo_wait\",\"target\":\"slo_write\",\"on\":\"always\"},"
                + "{\"edgeId\":\"e6\",\"source\":\"slo_write\",\"target\":\"slo_join\",\"on\":\"always\"},"
                + "{\"edgeId\":\"e7\",\"source\":\"slo_join\",\"target\":\"slo_end\",\"on\":\"always\"}]}";

        CompileOutcome outcome = compile(payload);
        assertThat(outcome.isOk()).as(outcome.errorSummary()).isTrue();
        assertThat(outcome.getSteps()).hasSize(4);
        assertThat(outcome.getSteps().get(0).getKind()).isEqualTo(StepKind.RUNTIME_GUARD);
        JSONObject cfg = JSONUtil.parseObj(outcome.getSteps().get(0).getStepConfig());
        assertThat(cfg.getInt("trueFirstStepNo")).isEqualTo(2);
        assertThat(cfg.getInt("trueLastStepNo")).isEqualTo(4);
        // fail 分支为空 → first=0 / last=-1，运行期不会误跳过 pass 分支
        assertThat(cfg.getInt("falseFirstStepNo")).isEqualTo(0);
        assertThat(cfg.getInt("falseLastStepNo")).isEqualTo(-1);
    }

    @Test
    @DisplayName("改造后的并行信号联动出库：pass 分支内嵌 PARALLEL_FORK，外层汇聚正确")
    void parallelGraph() {
        String payload = "{\"graphCode\":\"signal_linked_outbound_parallel\",\"strategyName\":\"SignalLinkedOutboundParallel\","
                + "\"displayName\":\"信号联动出库（并行）\",\"directionCode\":\"OUTBOUND\",\"description\":\"\","
                + "\"graphParams\":[],\"nodes\":["
                + "{\"nodeId\":\"slo_start\",\"nodeType\":\"START\",\"label\":\"任务触发\",\"position\":{\"x\":0,\"y\":0},\"params\":{}},"
                + "{\"nodeId\":\"slo_rguard\",\"nodeType\":\"RUNTIME_GUARD\",\"label\":\"仅出库方向\",\"position\":{\"x\":0,\"y\":100},\"params\":{\"onEvalError\":\"FAIL\",\"condition\":{\"logic\":\"AND\",\"rows\":[{\"field\":\"direction\",\"op\":\"eq\",\"value\":\"OUTBOUND\"}]}}},"
                + "{\"nodeId\":\"slo_move\",\"nodeType\":\"VEHICLE_MOVE\",\"label\":\"搬运\",\"position\":{\"x\":0,\"y\":200},\"params\":{\"vehicleClass\":\"CARRY\",\"fromPosition\":\"$source\",\"toPosition\":\"$target\",\"storageAisleCode\":\"$aisle\",\"expectFromState\":\"\",\"expectToState\":\"\",\"afterFromState\":\"FREE\",\"afterToState\":\"HAS_RACK_GOODS\",\"maxHeight\":\"\"}},"
                + "{\"nodeId\":\"slo_fork\",\"nodeType\":\"PARALLEL_FORK\",\"label\":\"并行分叉\",\"position\":{\"x\":0,\"y\":300},\"params\":{}},"
                + "{\"nodeId\":\"slo_wait\",\"nodeType\":\"SIGNAL_WAIT\",\"label\":\"等待放行\",\"position\":{\"x\":-200,\"y\":400},\"params\":{\"device\":\"SIM-PLC-01\",\"tag\":\"agvArrived\",\"expect\":\"1\",\"mode\":\"LEVEL\",\"fanout\":false,\"timeout\":\"PT1M\",\"onTimeout\":\"SUSPEND\"}},"
                + "{\"nodeId\":\"slo_write\",\"nodeType\":\"SIGNAL_WRITE\",\"label\":\"回写放行\",\"position\":{\"x\":200,\"y\":400},\"params\":{\"device\":\"SIM-PLC-01\",\"tag\":\"ready\",\"value\":\"1\",\"pulseMs\":500,\"verify\":true}},"
                + "{\"nodeId\":\"slo_inner_join\",\"nodeType\":\"PARALLEL_JOIN\",\"label\":\"内汇聚\",\"position\":{\"x\":0,\"y\":500},\"params\":{}},"
                + "{\"nodeId\":\"slo_join\",\"nodeType\":\"PARALLEL_JOIN\",\"label\":\"外汇聚\",\"position\":{\"x\":0,\"y\":600},\"params\":{}},"
                + "{\"nodeId\":\"slo_end\",\"nodeType\":\"END\",\"label\":\"结束\",\"position\":{\"x\":0,\"y\":700},\"params\":{}}],"
                + "\"edges\":["
                + "{\"edgeId\":\"e1\",\"source\":\"slo_start\",\"target\":\"slo_rguard\",\"on\":\"always\"},"
                + "{\"edgeId\":\"e2\",\"source\":\"slo_rguard\",\"target\":\"slo_move\",\"on\":\"pass\"},"
                + "{\"edgeId\":\"e3\",\"source\":\"slo_rguard\",\"target\":\"slo_join\",\"on\":\"fail\"},"
                + "{\"edgeId\":\"e4\",\"source\":\"slo_move\",\"target\":\"slo_fork\",\"on\":\"always\"},"
                + "{\"edgeId\":\"e5\",\"source\":\"slo_fork\",\"target\":\"slo_wait\",\"on\":\"always\"},"
                + "{\"edgeId\":\"e6\",\"source\":\"slo_fork\",\"target\":\"slo_write\",\"on\":\"always\"},"
                + "{\"edgeId\":\"e7\",\"source\":\"slo_wait\",\"target\":\"slo_inner_join\",\"on\":\"always\"},"
                + "{\"edgeId\":\"e8\",\"source\":\"slo_write\",\"target\":\"slo_inner_join\",\"on\":\"always\"},"
                + "{\"edgeId\":\"e9\",\"source\":\"slo_inner_join\",\"target\":\"slo_join\",\"on\":\"always\"},"
                + "{\"edgeId\":\"e10\",\"source\":\"slo_join\",\"target\":\"slo_end\",\"on\":\"always\"}]}";

        CompileOutcome outcome = compile(payload);
        assertThat(outcome.isOk()).as(outcome.errorSummary()).isTrue();
        assertThat(outcome.getSteps()).hasSize(4); // GUARD + MOVE + WAIT + WRITE
        JSONObject cfg = JSONUtil.parseObj(outcome.getSteps().get(0).getStepConfig());
        assertThat(cfg.getInt("trueFirstStepNo")).isEqualTo(2);
        assertThat(cfg.getInt("falseFirstStepNo")).isEqualTo(0);
        assertThat(cfg.getInt("falseLastStepNo")).isEqualTo(-1);
    }

    private static CompileOutcome compile(String payload) {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("source", "STORE-01");
        vars.put("target", "DOCK-01");
        vars.put("aisle", "A01");
        return PlanGraphCompiler.compile(JSONUtil.parseObj(payload), "T-USER", null, vars, PositionSearch.preview());
    }
}
