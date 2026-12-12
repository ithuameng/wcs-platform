package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONObject;
import com.warehouse.wcs.model.TaskStep;

import java.util.Collections;
import java.util.List;

/**
 * 图定义编译结果。
 *
 * <p>{@link #steps} 为可直接交给执行器的强类型步骤链；
 * {@link #guards} 为守卫声明（原样透传 JSON，由策略在 build() 入口求值）。</p>
 */
public class CompileOutcome {

    /** 是否编译通过（无 error 级诊断） */
    private final boolean ok;

    /** 编译产出的步骤链（stepNo 从 1 连续编号） */
    private final List<TaskStep> steps;

    /** 守卫声明：{nodeId, label, condition, onFail} */
    private final List<JSONObject> guards;

    /** 错误诊断（任一存在即 ok=false） */
    private final List<String> errors;

    /** 告警诊断（不阻断编译） */
    private final List<String> warnings;

    /** 编排期资源搜索会话（TARGET_SEARCH 落地用，可空）；持有已锁定位置以便失败回滚 */
    private final PositionSearch search;

    public CompileOutcome(boolean ok, List<TaskStep> steps, List<JSONObject> guards,
                          List<String> errors, List<String> warnings) {
        this(ok, steps, guards, errors, warnings, null);
    }

    public CompileOutcome(boolean ok, List<TaskStep> steps, List<JSONObject> guards,
                          List<String> errors, List<String> warnings, PositionSearch search) {
        this.ok = ok;
        this.steps = steps == null ? Collections.emptyList() : steps;
        this.guards = guards == null ? Collections.emptyList() : guards;
        this.errors = errors == null ? Collections.emptyList() : errors;
        this.warnings = warnings == null ? Collections.emptyList() : warnings;
        this.search = search;
    }

    public boolean isOk() { return ok; }

    public List<TaskStep> getSteps() { return steps; }

    public List<JSONObject> getGuards() { return guards; }

    public List<String> getErrors() { return errors; }

    public List<String> getWarnings() { return warnings; }

    public PositionSearch getSearch() { return search; }

    /** 编排期资源搜索已锁定的位置数量 */
    public int getLockedCount() {
        return search == null ? 0 : search.lockedCount();
    }

    /**
     * 释放编排期资源搜索锁定的位置（用于「编译失败」与「守卫不通过让位」两条路径）。
     *
     * @return 实际释放成功的位置数
     */
    public int releaseSearchLocks() {
        return search == null ? 0 : search.releaseAll();
    }

    /** 错误诊断汇总为单行文案（日志/失败原因用） */
    public String errorSummary() {
        return String.join("；", errors);
    }
}
