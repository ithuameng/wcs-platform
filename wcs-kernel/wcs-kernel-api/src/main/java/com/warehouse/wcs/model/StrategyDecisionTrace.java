package com.warehouse.wcs.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 单个策略的决策追踪记录
 *
 * 记录策略尝试的完整过程：发现了哪些候选位置、每个候选被选中/排除的原因、
 * 最终选择了哪个、生成了哪些步骤。
 */
public class StrategyDecisionTrace {

    /** 策略在链中的索引（0-based） */
    private int index;

    /** 策略类名 */
    private String strategyName;

    /** 是否成功 */
    private boolean success;

    /** 失败原因（仅失败时有效） */
    private String failureReason;

    /** 失败原因详情（含对 ctx 的补充说明） */
    private String failureDetail;

    /** 候选位置列表（含排除原因） */
    private List<CandidatePosition> candidates;

    /** 生成的步骤简要列表 */
    private List<StepSummary> steps;

    /** 该策略构建耗时（纳秒） */
    private long buildTimeNanos;

    /** 搜索范围描述（如"巷道A, 同排3"） */
    private String searchScope;

    /** 图策略的图编码（非图策略为 null） */
    private String graphCode;

    /** 图策略编排期锁定的图版本号（非图策略为 null） */
    private Integer graphVersion;

    public StrategyDecisionTrace() {
        this.candidates = new ArrayList<>();
        this.steps = new ArrayList<>();
    }

    public StrategyDecisionTrace(int index, String strategyName) {
        this();
        this.index = index;
        this.strategyName = strategyName;
    }

    // ==================== Getter / Setter ====================

    public int getIndex() { return index; }
    public void setIndex(int index) { this.index = index; }

    public String getStrategyName() { return strategyName; }
    public void setStrategyName(String strategyName) { this.strategyName = strategyName; }

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }

    public String getFailureDetail() { return failureDetail; }
    public void setFailureDetail(String failureDetail) { this.failureDetail = failureDetail; }

    public List<CandidatePosition> getCandidates() { return candidates; }
    public void setCandidates(List<CandidatePosition> candidates) { this.candidates = candidates; }

    public List<StepSummary> getSteps() { return steps; }
    public void setSteps(List<StepSummary> steps) { this.steps = steps; }

    public long getBuildTimeNanos() { return buildTimeNanos; }
    public void setBuildTimeNanos(long buildTimeNanos) { this.buildTimeNanos = buildTimeNanos; }

    public String getSearchScope() { return searchScope; }
    public void setSearchScope(String searchScope) { this.searchScope = searchScope; }

    public String getGraphCode() { return graphCode; }
    public void setGraphCode(String graphCode) { this.graphCode = graphCode; }

    public Integer getGraphVersion() { return graphVersion; }
    public void setGraphVersion(Integer graphVersion) { this.graphVersion = graphVersion; }

    public void addCandidate(CandidatePosition candidate) {
        this.candidates.add(candidate);
    }

    public void addStep(StepSummary step) {
        this.steps.add(step);
    }

    /** 格式化耗时（微秒） */
    public long getBuildTimeUs() {
        return buildTimeNanos / 1000;
    }

    // ==================== 内嵌类 ====================

    /**
     * 候选位置
     */
    public static class CandidatePosition {
        /** 库位编码 */
        private String positionCode;
        /** 巷道编码 */
        private String aisleCode;
        /** 排号 */
        private Integer rowNo;
        /** 区域类型 */
        private String zoneType;
        /** 当前状态 */
        private String currentState;
        /** 排除原因（null=被选中，非null=被排除） */
        private String rejectReason;
        /** 是否被选中 */
        private boolean selected;
        /** 该候选的查找轮次（"第1轮:同排"、"第2轮:其他排" 等） */
        private String searchRound;

        public CandidatePosition() {}

        public CandidatePosition(String positionCode, String rejectReason) {
            this.positionCode = positionCode;
            this.rejectReason = rejectReason;
            this.selected = (rejectReason == null);
        }

        public static CandidatePosition selected(String positionCode, String aisleCode, Integer rowNo,
                                                  String zoneType, String currentState, String searchRound) {
            CandidatePosition cp = new CandidatePosition();
            cp.positionCode = positionCode;
            cp.aisleCode = aisleCode;
            cp.rowNo = rowNo;
            cp.zoneType = zoneType;
            cp.currentState = currentState;
            cp.selected = true;
            cp.searchRound = searchRound;
            return cp;
        }

        public static CandidatePosition rejected(String positionCode, String aisleCode, Integer rowNo,
                                                  String zoneType, String currentState, String rejectReason,
                                                  String searchRound) {
            CandidatePosition cp = new CandidatePosition();
            cp.positionCode = positionCode;
            cp.aisleCode = aisleCode;
            cp.rowNo = rowNo;
            cp.zoneType = zoneType;
            cp.currentState = currentState;
            cp.rejectReason = rejectReason;
            cp.selected = false;
            cp.searchRound = searchRound;
            return cp;
        }

        public String getPositionCode() { return positionCode; }
        public void setPositionCode(String positionCode) { this.positionCode = positionCode; }

        public String getAisleCode() { return aisleCode; }
        public void setAisleCode(String aisleCode) { this.aisleCode = aisleCode; }

        public Integer getRowNo() { return rowNo; }
        public void setRowNo(Integer rowNo) { this.rowNo = rowNo; }

        public String getZoneType() { return zoneType; }
        public void setZoneType(String zoneType) { this.zoneType = zoneType; }

        public String getCurrentState() { return currentState; }
        public void setCurrentState(String currentState) { this.currentState = currentState; }

        public String getRejectReason() { return rejectReason; }
        public void setRejectReason(String rejectReason) { this.rejectReason = rejectReason; }

        public boolean isSelected() { return selected; }
        public void setSelected(boolean selected) { this.selected = selected; }

        public String getSearchRound() { return searchRound; }
        public void setSearchRound(String searchRound) { this.searchRound = searchRound; }
    }

    /**
     * 步骤摘要
     */
    public static class StepSummary {
        private int stepOrder;
        private String stepType;
        private String fromCode;
        private String toCode;
        private String fromState;
        private String toState;

        public StepSummary() {}

        public StepSummary(int stepOrder, String stepType, String fromCode, String toCode,
                           String fromState, String toState) {
            this.stepOrder = stepOrder;
            this.stepType = stepType;
            this.fromCode = fromCode;
            this.toCode = toCode;
            this.fromState = fromState;
            this.toState = toState;
        }

        public int getStepOrder() { return stepOrder; }
        public void setStepOrder(int stepOrder) { this.stepOrder = stepOrder; }

        public String getStepType() { return stepType; }
        public void setStepType(String stepType) { this.stepType = stepType; }

        public String getFromCode() { return fromCode; }
        public void setFromCode(String fromCode) { this.fromCode = fromCode; }

        public String getToCode() { return toCode; }
        public void setToCode(String toCode) { this.toCode = toCode; }

        public String getFromState() { return fromState; }
        public void setFromState(String fromState) { this.fromState = fromState; }

        public String getToState() { return toState; }
        public void setToState(String toState) { this.toState = toState; }
    }
}
