package com.abassistant.agent;

import com.abassistant.executor.ExecutionStatus;
import com.abassistant.planner.Plan;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.HashMap;
import java.util.Map;

/**
 * Result returned by a SubAgent after completing its task.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SubAgentResult {

    /**
     * Name of the SubAgent that produced this result
     */
    private String subAgentName;

    /**
     * The stepId this SubAgent was associated with (if any)
     */
    private String stepId;

    /**
     * The final answer produced by the SubAgent
     */
    private String answer;

    /**
     * The plan that the SubAgent created and executed
     */
    private Plan subPlan;

    /**
     * Tool results collected during SubAgent execution
     */
    private Map<String, Object> toolResults = new HashMap<>();

    /**
     * Confidence level of the result (0.0 to 1.0)
     */
    private Double confidence;

    /**
     * Error message if execution failed
     */
    private String error;

    /**
     * Current execution status
     */
    private ExecutionStatus status;

    public String getSubAgentName() {
        return subAgentName;
    }

    public void setSubAgentName(String subAgentName) {
        this.subAgentName = subAgentName;
    }

    public String getStepId() {
        return stepId;
    }

    public void setStepId(String stepId) {
        this.stepId = stepId;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public Plan getSubPlan() {
        return subPlan;
    }

    public void setSubPlan(Plan subPlan) {
        this.subPlan = subPlan;
    }

    public Map<String, Object> getToolResults() {
        return toolResults;
    }

    public void setToolResults(Map<String, Object> toolResults) {
        this.toolResults = toolResults;
    }

    public Double getConfidence() {
        return confidence;
    }

    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }

    public ExecutionStatus getStatus() {
        return status;
    }

    public void setStatus(ExecutionStatus status) {
        this.status = status;
    }

    // Factory methods for convenience

    public static SubAgentResult success(String subAgentName, String answer, Plan subPlan, Map<String, Object> toolResults) {
        SubAgentResult result = new SubAgentResult();
        result.setSubAgentName(subAgentName);
        result.setAnswer(answer);
        result.setSubPlan(subPlan);
        result.setToolResults(toolResults);
        result.setStatus(ExecutionStatus.COMPLETED);
        result.setConfidence(0.8); // Default confidence
        return result;
    }

    public static SubAgentResult error(String subAgentName, String error) {
        SubAgentResult result = new SubAgentResult();
        result.setSubAgentName(subAgentName);
        result.setError(error);
        result.setStatus(ExecutionStatus.FAILED);
        return result;
    }

    public static SubAgentResult running(String subAgentName, String stepId) {
        SubAgentResult result = new SubAgentResult();
        result.setSubAgentName(subAgentName);
        result.setStepId(stepId);
        result.setStatus(ExecutionStatus.RUNNING);
        return result;
    }
}
