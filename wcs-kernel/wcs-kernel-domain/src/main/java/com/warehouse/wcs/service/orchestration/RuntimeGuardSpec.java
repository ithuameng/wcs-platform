package com.warehouse.wcs.service.orchestration;

import cn.hutool.json.JSONObject;

/**
 * RUNTIME_GUARD 步骤的 stepConfig 规格（运行期条件分支）。
 *
 * <p>与编排期 GUARD 的本质差异：编排期 GUARD 在策略 build() 里求值、不产出步骤、
 * 条件不满足就让位给下一条策略；运行期守卫产出<b>真实步骤</b>，在任务执行到此处时
 * 按<b>实时上下文</b>求值，选中一条分支、把另一条分支上的步骤标记 SKIPPED，
 * 支持"检测 NG 走异常处置分支、OK 继续主线"这类运行期分流。</p>
 *
 * <pre>{@code
 * {
 *   "condition": {"logic":"AND","rows":[{"field":"...","op":"eq","value":"..."}]},
 *   "trueFirstStepNo": 3,   // 条件满足分支的入口 stepNo
 *   "falseFirstStepNo": 6,  // 条件不满足分支的入口 stepNo
 *   "joinStepNo": 9,        // 两分支汇聚后的 stepNo（可选；缺省取整链末尾+1）
 *   "onEvalError": "FAIL"   // 表达式求值异常时 FAIL（失败）/ FALSE（走 false 分支）
 * }
 * }</pre>
 *
 * <p>条件表达式复用 {@code GuardExpressionEngine} 与 {@code GuardVars}（字段名/运算符
 * 与编排期守卫完全一致），变量取自任务的实时上下文（方向 / 目标位 / 起止位实时状态）。</p>
 */
public class RuntimeGuardSpec {

    /** 条件 JSON（GuardExpressionEngine.evaluate 的输入，见 GuardSpec） */
    private JSONObject condition;

    /** 条件满足分支的首步 stepNo（1-based） */
    private Integer trueFirstStepNo;

    /** 条件不满足分支的首步 stepNo（1-based） */
    private Integer falseFirstStepNo;

    /** 条件满足分支的末步 stepNo（含） */
    private Integer trueLastStepNo;

    /** 条件不满足分支的末步 stepNo（含） */
    private Integer falseLastStepNo;

    /** 两分支汇聚后的首步 stepNo；为 null 表示分支走到计划结束 */
    private Integer joinStepNo;

    /** 求值异常策略：FAIL（默认，失败收口）/ FALSE（按不满足分支继续） */
    private String onEvalError;

    public JSONObject getCondition() {
        return condition;
    }

    public void setCondition(JSONObject condition) {
        this.condition = condition;
    }

    public Integer getTrueFirstStepNo() {
        return trueFirstStepNo;
    }

    public void setTrueFirstStepNo(Integer trueFirstStepNo) {
        this.trueFirstStepNo = trueFirstStepNo;
    }

    public Integer getFalseFirstStepNo() {
        return falseFirstStepNo;
    }

    public void setFalseFirstStepNo(Integer falseFirstStepNo) {
        this.falseFirstStepNo = falseFirstStepNo;
    }

    public Integer getTrueLastStepNo() {
        return trueLastStepNo;
    }

    public void setTrueLastStepNo(Integer trueLastStepNo) {
        this.trueLastStepNo = trueLastStepNo;
    }

    public Integer getFalseLastStepNo() {
        return falseLastStepNo;
    }

    public void setFalseLastStepNo(Integer falseLastStepNo) {
        this.falseLastStepNo = falseLastStepNo;
    }

    public Integer getJoinStepNo() {
        return joinStepNo;
    }

    public void setJoinStepNo(Integer joinStepNo) {
        this.joinStepNo = joinStepNo;
    }

    public String getOnEvalError() {
        return onEvalError;
    }

    public void setOnEvalError(String onEvalError) {
        this.onEvalError = onEvalError;
    }

    /** 求值异常是否按"不满足"分支继续 */
    public boolean failAsFalse() {
        return "FALSE".equalsIgnoreCase(onEvalError);
    }
}
