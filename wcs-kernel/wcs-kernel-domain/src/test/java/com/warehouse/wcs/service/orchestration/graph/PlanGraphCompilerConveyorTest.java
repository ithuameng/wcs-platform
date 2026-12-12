package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.model.StepKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 策略图编译器：CONVEYOR_MOVE 输送线搬运节点的 stepConfig 编译与变量替换。
 */
class PlanGraphCompilerConveyorTest {

    @Test
    @DisplayName("CONVEYOR_MOVE：产出不占车辆的输送线搬运步骤，配置透传且支持 $变量替换")
    void conveyorMoveConfig() {
        JSONObject params = new JSONObject();
        params.set("device", "$plc");
        params.set("startTag", "Conv1.Start");
        params.set("startValue", "1");
        params.set("startPulseMs", 800);
        params.set("doneTag", "Conv1.AtTarget");
        params.set("doneExpect", "1");
        params.set("timeout", "PT5M");
        params.set("onTimeout", "FAIL");
        params.set("fanout", true);

        CompileOutcome outcome = compile(params);
        assertThat(outcome.isOk()).as(outcome.errorSummary()).isTrue();
        assertThat(outcome.getSteps()).hasSize(1);

        var step = outcome.getSteps().get(0);
        assertThat(step.getKind()).isEqualTo(StepKind.CONVEYOR_MOVE);
        assertThat(step.getVehicleClass()).isNull();

        JSONObject cfg = JSONUtil.parseObj(step.getStepConfig());
        assertThat(cfg.getStr("device")).isEqualTo("PLC-02");
        assertThat(cfg.getStr("startTag")).isEqualTo("Conv1.Start");
        assertThat(cfg.getStr("startValue")).isEqualTo("1");
        assertThat(cfg.getInt("startPulseMs")).isEqualTo(800);
        assertThat(cfg.getStr("doneTag")).isEqualTo("Conv1.AtTarget");
        assertThat(cfg.getStr("doneExpect")).isEqualTo("1");
        assertThat(cfg.getStr("timeout")).isEqualTo("PT5M");
        assertThat(cfg.getStr("onTimeout")).isEqualTo("FAIL");
        assertThat(cfg.getBool("fanout")).isTrue();
    }

    @Test
    @DisplayName("CONVEYOR_MOVE：startValue/doneExpect 缺省补 \"1\"，onTimeout 默认 SUSPEND")
    void conveyorMoveDefaults() {
        JSONObject params = new JSONObject();
        params.set("device", "PLC-01");
        params.set("startTag", "Conv1.Start");
        params.set("doneTag", "Conv1.AtTarget");
        params.set("timeout", "PT5M");

        CompileOutcome outcome = compile(params);
        assertThat(outcome.isOk()).as(outcome.errorSummary()).isTrue();

        JSONObject cfg = JSONUtil.parseObj(outcome.getSteps().get(0).getStepConfig());
        assertThat(cfg.getStr("startValue")).isEqualTo("1");
        assertThat(cfg.getStr("doneExpect")).isEqualTo("1");
        assertThat(cfg.getStr("onTimeout")).isEqualTo("SUSPEND");
        assertThat(cfg.getInt("startPulseMs")).isNull();
    }

    @Test
    @DisplayName("CONVEYOR_MOVE：缺 timeout → 编译失败并给出具体诊断")
    void conveyorMoveMissingTimeout() {
        JSONObject params = new JSONObject();
        params.set("device", "PLC-01");
        params.set("startTag", "Conv1.Start");
        params.set("doneTag", "Conv1.AtTarget");

        CompileOutcome outcome = compile(params);
        assertThat(outcome.isOk()).isFalse();
        assertThat(outcome.errorSummary()).contains("超时");
    }

    private static CompileOutcome compile(JSONObject params) {
        JSONObject graph = new JSONObject();
        graph.set("strategyName", "TEST_CONVEYOR");
        graph.set("displayName", "输送线测试");
        JSONArray graphParams = new JSONArray();
        graphParams.add(kv("key", "plc", "label", "PLC", "value", "PLC-02"));
        graph.set("graphParams", graphParams);

        JSONArray nodes = new JSONArray();
        nodes.add(node("n1", "START", "开始", new JSONObject()));
        nodes.add(node("n2", "CONVEYOR_MOVE", "输送线搬运", params));
        nodes.add(node("n3", "END", "结束", new JSONObject()));
        graph.set("nodes", nodes);

        JSONArray edges = new JSONArray();
        edges.add(kv("source", "n1", "target", "n2"));
        edges.add(kv("source", "n2", "target", "n3"));
        graph.set("edges", edges);

        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("source", "B01-01");
        return PlanGraphCompiler.compile(graph, "T-CONVEYOR", null, vars, PositionSearch.preview());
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
