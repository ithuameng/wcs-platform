package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 策略图编译器：RUNTIME_GUARD 运行期分支节点的步骤产出、互斥链编译与 stepNo 连续性。
 */
class PlanGraphCompilerRuntimeGuardTest {

    @Test
    @DisplayName("RUNTIME_GUARD：守卫步骤 + pass/fail 两分支都编译进步骤链，stepNo 连续")
    void compilesBothBranches() {
        JSONObject cond = new JSONObject();
        cond.set("expression", "direction == 'INBOUND'");

        CompileOutcome outcome = compile(cond);
        assertThat(outcome.isOk()).as(outcome.errorSummary()).isTrue();
        List<TaskStep> steps = outcome.getSteps();
        // START → RUNTIME_GUARD(1) → pass SIGNAL_WRITE(2) → fail SIGNAL_WRITE(3) → JOIN → SIGNAL_WRITE(4) → END
        assertThat(steps).hasSize(4);
        assertThat(steps.get(0).getKind()).isEqualTo(StepKind.RUNTIME_GUARD);
        assertThat(steps.get(0).getVehicleClass()).isNull();
        for (int i = 0; i < steps.size(); i++) {
            assertThat(steps.get(i).getStepNo()).isEqualTo(i + 1);
        }

        JSONObject cfg = JSONUtil.parseObj(steps.get(0).getStepConfig());
        assertThat(cfg.getStr("onEvalError")).isEqualTo("FAIL");
        assertThat(cfg.getInt("trueFirstStepNo")).isEqualTo(2);
        assertThat(cfg.getInt("trueLastStepNo")).isEqualTo(2);
        assertThat(cfg.getInt("falseFirstStepNo")).isEqualTo(3);
        assertThat(cfg.getInt("falseLastStepNo")).isEqualTo(3);
        assertThat(cfg.getInt("joinStepNo")).isEqualTo(4);
        assertThat(steps.get(1).getKind()).isEqualTo(StepKind.SIGNAL_WRITE);
        assertThat(steps.get(2).getKind()).isEqualTo(StepKind.SIGNAL_WRITE);
        assertThat(steps.get(3).getKind()).isEqualTo(StepKind.SIGNAL_WRITE);
    }

    @Test
    @DisplayName("RUNTIME_GUARD：缺少条件 → 编译失败并给出具体诊断")
    void missingCondition() {
        CompileOutcome outcome = compile(null);
        assertThat(outcome.isOk()).isFalse();
        assertThat(outcome.errorSummary()).contains("条件");
    }

    @Test
    @DisplayName("RUNTIME_GUARD：两分支未汇聚到同一 PARALLEL_JOIN → 编译失败")
    void branchesNotJoined() {
        CompileOutcome outcome = compileGraph(new JSONObject(), false);
        assertThat(outcome.isOk()).isFalse();
        assertThat(outcome.errorSummary()).contains("汇聚");
    }

    private static CompileOutcome compile(JSONObject condition) {
        JSONObject params = new JSONObject();
        if (condition != null) {
            params.set("condition", condition);
        }
        return compileGraph(params, true);
    }

    /** joined=true 时 pass/fail 均连到 join；false 时 fail 直连 END（不汇聚） */
    private static CompileOutcome compileGraph(JSONObject params, boolean joined) {
        JSONObject graph = new JSONObject();
        graph.set("strategyName", "TEST_RUNTIME_GUARD");
        graph.set("displayName", "运行期分支测试");
        graph.set("edges", new JSONArray());

        JSONArray nodes = new JSONArray();
        nodes.add(node("n1", "START", "开始", new JSONObject()));
        nodes.add(node("n2", "RUNTIME_GUARD", "运行期分支", params));
        JSONObject passWrite = new JSONObject();
        passWrite.set("device", "PLC-01");
        passWrite.set("tag", "T.OK");
        passWrite.set("value", "1");
        nodes.add(node("n3", "SIGNAL_WRITE", "满足分支", passWrite));
        JSONObject failWrite = new JSONObject();
        failWrite.set("device", "PLC-01");
        failWrite.set("tag", "T.NG");
        failWrite.set("value", "1");
        nodes.add(node("n4", "SIGNAL_WRITE", "不满足分支", failWrite));
        nodes.add(node("n5", "PARALLEL_JOIN", "汇聚", new JSONObject()));
        JSONObject postWrite = new JSONObject();
        postWrite.set("device", "PLC-01");
        postWrite.set("tag", "T.POST");
        postWrite.set("value", "1");
        nodes.add(node("n6", "SIGNAL_WRITE", "汇聚后", postWrite));
        nodes.add(node("n7", "END", "结束", new JSONObject()));
        graph.set("nodes", nodes);

        JSONArray edges = new JSONArray();
        edges.add(edge("e1", "n1", "n2", "always"));
        edges.add(edge("e2", "n2", "n3", "pass"));
        edges.add(edge("e3", "n2", joined ? "n4" : "n7", "fail"));
        edges.add(edge("e4", "n3", "n5", "always"));
        if (joined) {
            edges.add(edge("e5", "n4", "n5", "always"));
        }
        edges.add(edge("e6", "n5", "n6", "always"));
        edges.add(edge("e7", "n6", "n7", "always"));
        graph.set("edges", edges);

        Map<String, String> vars = new LinkedHashMap<>();
        return PlanGraphCompiler.compile(graph, "T-RG", null, vars, PositionSearch.preview());
    }

    private static JSONObject node(String id, String type, String label, JSONObject params) {
        JSONObject n = new JSONObject();
        n.set("nodeId", id);
        n.set("nodeType", type);
        n.set("label", label);
        n.set("params", params);
        return n;
    }

    private static JSONObject edge(String id, String source, String target, String on) {
        JSONObject e = new JSONObject();
        e.set("edgeId", id);
        e.set("source", source);
        e.set("target", target);
        e.set("on", on);
        return e;
    }
}
