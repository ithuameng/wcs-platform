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
 * 策略图编译器：SIGNAL_WAIT 多条件 / SIGNAL_WRITE 批量写的 stepConfig 透传与变量替换。
 */
class PlanGraphCompilerSignalTest {

    @Test
    @DisplayName("多条件等待 + 批量写：数组覆盖单字段，且支持 $变量替换")
    void multiSignalConfig() {
        JSONObject waitParams = new JSONObject();
        waitParams.set("timeout", "PT10M");
        waitParams.set("logic", "ANY");
        JSONArray conditions = new JSONArray();
        conditions.add(kv("device", "$plc", "tag", "A.Allow", "expect", "1", "mode", "EDGE"));
        conditions.add(kv("device", "PLC-01", "tag", "B.Allow", "expect", "0"));
        waitParams.set("conditions", conditions);

        JSONObject writeParams = new JSONObject();
        writeParams.set("verify", true);
        JSONArray writes = new JSONArray();
        writes.add(kv("device", "PLC-01", "tag", "R.Mode", "value", "3", "pulseMs", 500));
        writes.add(kv("device", "PLC-01", "tag", "R.Speed", "value", "$speed"));
        writeParams.set("writes", writes);

        CompileOutcome outcome = compile(waitParams, writeParams);
        assertThat(outcome.isOk()).as(outcome.errorSummary()).isTrue();
        assertThat(outcome.getSteps()).hasSize(2);
        assertThat(outcome.getSteps().get(0).getKind()).isEqualTo(StepKind.SIGNAL_WAIT);
        assertThat(outcome.getSteps().get(1).getKind()).isEqualTo(StepKind.SIGNAL_WRITE);

        JSONObject waitCfg = JSONUtil.parseObj(outcome.getSteps().get(0).getStepConfig());
        JSONArray conds = waitCfg.getJSONArray("conditions");
        assertThat(conds).hasSize(2);
        assertThat(conds.getJSONObject(0).getStr("device")).isEqualTo("PLC-02");
        assertThat(conds.getJSONObject(0).getStr("mode")).isEqualTo("EDGE");
        assertThat(conds.getJSONObject(1).getStr("expect")).isEqualTo("0");
        assertThat(waitCfg.getStr("logic")).isEqualTo("ANY");
        assertThat(waitCfg.getStr("device")).isNull();

        JSONObject writeCfg = JSONUtil.parseObj(outcome.getSteps().get(1).getStepConfig());
        JSONArray ws = writeCfg.getJSONArray("writes");
        assertThat(ws).hasSize(2);
        assertThat(ws.getJSONObject(0).getInt("pulseMs")).isEqualTo(500);
        assertThat(ws.getJSONObject(1).getStr("value")).isEqualTo("1200");
        assertThat(writeCfg.getBool("verify")).isTrue();
        assertThat(writeCfg.getStr("tag")).isNull();
    }

    @Test
    @DisplayName("多条件缺 expect → 编译失败并给出具体诊断")
    void invalidCondition() {
        JSONObject waitParams = new JSONObject();
        waitParams.set("timeout", "PT10M");
        JSONArray conditions = new JSONArray();
        conditions.add(kv("device", "PLC-01", "tag", "A.Allow"));
        waitParams.set("conditions", conditions);

        CompileOutcome outcome = compile(waitParams, singleWriteParams());
        assertThat(outcome.isOk()).isFalse();
        assertThat(outcome.errorSummary()).contains("conditions[1]").contains("期望值");
    }

    @Test
    @DisplayName("conditions/writes 为空时仍按单字段编译（存量图兼容）")
    void singleFieldCompat() {
        JSONObject waitParams = new JSONObject();
        waitParams.set("device", "PLC-01");
        waitParams.set("tag", "A.Allow");
        waitParams.set("expect", "1");
        waitParams.set("timeout", "PT10M");
        waitParams.set("conditions", new JSONArray());

        CompileOutcome outcome = compile(waitParams, singleWriteParams());
        assertThat(outcome.isOk()).as(outcome.errorSummary()).isTrue();
        JSONObject waitCfg = JSONUtil.parseObj(outcome.getSteps().get(0).getStepConfig());
        assertThat(waitCfg.getStr("device")).isEqualTo("PLC-01");
        assertThat(waitCfg.getJSONArray("conditions")).isNull();
        JSONObject writeCfg = JSONUtil.parseObj(outcome.getSteps().get(1).getStepConfig());
        assertThat(writeCfg.getStr("tag")).isEqualTo("R.Mode");
        assertThat(writeCfg.getJSONArray("writes")).isNull();
    }

    private static JSONObject singleWriteParams() {
        JSONObject p = new JSONObject();
        p.set("device", "PLC-01");
        p.set("tag", "R.Mode");
        p.set("value", "3");
        p.set("writes", new JSONArray());
        return p;
    }

    private static CompileOutcome compile(JSONObject waitParams, JSONObject writeParams) {
        JSONObject graph = new JSONObject();
        graph.set("strategyName", "TEST_SIGNAL");
        graph.set("displayName", "信号测试");
        JSONArray graphParams = new JSONArray();
        graphParams.add(kv("key", "plc", "label", "PLC", "value", "PLC-02"));
        graphParams.add(kv("key", "speed", "label", "速度", "value", "1200"));
        graph.set("graphParams", graphParams);

        JSONArray nodes = new JSONArray();
        nodes.add(node("n1", "START", "开始", new JSONObject()));
        nodes.add(node("n2", "SIGNAL_WAIT", "等待放行", waitParams));
        nodes.add(node("n3", "SIGNAL_WRITE", "写入配方", writeParams));
        nodes.add(node("n4", "END", "结束", new JSONObject()));
        graph.set("nodes", nodes);

        JSONArray edges = new JSONArray();
        edges.add(kv("source", "n1", "target", "n2"));
        edges.add(kv("source", "n2", "target", "n3"));
        edges.add(kv("source", "n3", "target", "n4"));
        graph.set("edges", edges);

        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("source", "B01-01");
        return PlanGraphCompiler.compile(graph, "T-TEST", null, vars, PositionSearch.preview());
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
