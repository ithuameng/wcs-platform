package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 策略图编译器：DEVICE_MOVE 固定式设备搬运节点的 stepConfig / requestData 编译与变量替换。
 */
class PlanGraphCompilerDeviceTest {

    @Test
    @DisplayName("DEVICE_MOVE：产出不占车辆的设备搬运步骤，stepConfig/位置/状态透传且支持 $变量")
    void deviceMoveCompile() {
        JSONObject params = new JSONObject();
        params.set("device", "$stacker");
        params.set("command", "MOVE");
        params.set("fromPosition", "$source");
        params.set("toPosition", "RACK-01");
        params.set("expectFromState", "HAS_RACK_GOODS");
        params.set("afterFromState", "FREE");
        params.set("afterToState", "HAS_RACK_GOODS");
        params.set("storageAisleCode", "A01");

        CompileOutcome outcome = compile(params);
        assertThat(outcome.isOk()).as(outcome.errorSummary()).isTrue();
        assertThat(outcome.getSteps()).hasSize(1);

        var step = outcome.getSteps().get(0);
        assertThat(step.getKind()).isEqualTo(StepKind.DEVICE_MOVE);
        assertThat(step.getVehicleClass()).isNull();
        assertThat(step.getFromPosition()).isEqualTo("B01-01");
        assertThat(step.getToPosition()).isEqualTo("RACK-01");
        assertThat(step.getExpectFromState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(step.getAfterFromState()).isEqualTo(PositionState.FREE);
        assertThat(step.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(step.getStorageAisleCode()).isEqualTo("A01");

        JSONObject cfg = JSONUtil.parseObj(step.getStepConfig());
        assertThat(cfg.getStr("device")).isEqualTo("STACKER-01");
        assertThat(cfg.getStr("command")).isEqualTo("MOVE");

        // 规范下发报文：batchNumber=stepId（回调关联键）、type=command、source/target 点位码
        JSONObject req = JSONUtil.parseObj(step.getRequestData());
        assertThat(req.getStr("batchNumber")).isEqualTo(step.getStepId());
        assertThat(req.getStr("type")).isEqualTo("MOVE");
        assertThat(req.getStr("sourceCode")).isEqualTo("B01-01");
        assertThat(req.getStr("targetCode")).isEqualTo("RACK-01");
    }

    @Test
    @DisplayName("DEVICE_MOVE：起止位留空回落当前核心位，动作编码支持 $变量")
    void deviceMoveDefaultsToCurrentPos() {
        JSONObject params = new JSONObject();
        params.set("device", "STACKER-01");
        params.set("command", "$cmd");

        CompileOutcome outcome = compile(params);
        assertThat(outcome.isOk()).as(outcome.errorSummary()).isTrue();

        var step = outcome.getSteps().get(0);
        assertThat(step.getFromPosition()).isEqualTo(step.getToPosition());
        JSONObject cfg = JSONUtil.parseObj(step.getStepConfig());
        assertThat(cfg.getStr("command")).isEqualTo("PICK");
        JSONObject req = JSONUtil.parseObj(step.getRequestData());
        assertThat(req.getStr("type")).isEqualTo("PICK");
        assertThat(req.getStr("sourceCode")).isEqualTo(step.getFromPosition());
        assertThat(req.getStr("targetCode")).isEqualTo(step.getToPosition());
    }

    @Test
    @DisplayName("DEVICE_MOVE：缺 device / command → 编译失败并给出具体诊断")
    void deviceMoveMissingRequired() {
        CompileOutcome noDevice = compile(new JSONObject());
        assertThat(noDevice.isOk()).isFalse();
        assertThat(noDevice.errorSummary()).contains("设备");

        JSONObject params = new JSONObject();
        params.set("device", "STACKER-01");
        CompileOutcome noCommand = compile(params);
        assertThat(noCommand.isOk()).isFalse();
        assertThat(noCommand.errorSummary()).contains("动作编码");
    }

    private static CompileOutcome compile(JSONObject params) {
        JSONObject graph = new JSONObject();
        graph.set("strategyName", "TEST_DEVICE");
        graph.set("displayName", "设备搬运测试");
        JSONArray graphParams = new JSONArray();
        graphParams.add(kv("key", "stacker", "label", "堆垛机", "value", "STACKER-01"));
        graphParams.add(kv("key", "cmd", "label", "动作", "value", "PICK"));
        graph.set("graphParams", graphParams);

        JSONArray nodes = new JSONArray();
        nodes.add(node("n1", "START", "开始", new JSONObject()));
        nodes.add(node("n2", "DEVICE_MOVE", "设备搬运", params));
        nodes.add(node("n3", "END", "结束", new JSONObject()));
        graph.set("nodes", nodes);

        JSONArray edges = new JSONArray();
        edges.add(kv("source", "n1", "target", "n2"));
        edges.add(kv("source", "n2", "target", "n3"));
        graph.set("edges", edges);

        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("source", "B01-01");
        return PlanGraphCompiler.compile(graph, "T-DEVICE", null, vars, PositionSearch.preview());
    }

    private static JSONObject node(String id, String type, String label, JSONObject params) {
        JSONObject n = new JSONObject();
        n.set("nodeId", id);
        n.set("nodeType", type);
        n.set("label", label);
        n.set("params", params);
        return n;
    }

    private static JSONObject kv(Object... pairs) {
        JSONObject o = new JSONObject();
        for (int i = 0; i < pairs.length; i += 2) {
            o.set(String.valueOf(pairs[i]), pairs[i + 1]);
        }
        return o;
    }
}
