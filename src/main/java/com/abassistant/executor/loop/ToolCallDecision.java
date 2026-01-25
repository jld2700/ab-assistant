package com.abassistant.executor.loop;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

/**
 * Decision made by LLM in Plan-Act Loop:
 * - ASK_USER: Need to ask user for clarification
 * - CONTINUE: Call another tool to gather more information
 * - SUB_AGENT: Delegate task to a specialized SubAgent
 * - DONE: Task completed, return final answer
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ToolCallDecision {
    private ActionType action;

    // For CONTINUE action
    @JsonProperty("tool")
    private String toolName;
    private Map<String, Object> toolArgs;

    // For SUB_AGENT action
    @JsonProperty("subAgentName")
    private String subAgentName;
    @JsonProperty("subAgentTask")
    private String subAgentTask;

    // Common fields
    private String reason;
    private String answer;
    private String question;  // For ASK_USER action

    public enum ActionType {
        ASK_USER,    // Need to ask user for clarification
        CONTINUE,    // Need to call a tool
        SUB_AGENT,   // Delegate to specialized SubAgent
        DONE         // Task completed
    }

    public ActionType getAction() {
        return action;
    }

    public void setAction(ActionType action) {
        this.action = action;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public Map<String, Object> getToolArgs() {
        return toolArgs;
    }

    public void setToolArgs(Map<String, Object> toolArgs) {
        this.toolArgs = toolArgs;
    }

    public String getSubAgentName() {
        return subAgentName;
    }

    public void setSubAgentName(String subAgentName) {
        this.subAgentName = subAgentName;
    }

    public String getSubAgentTask() {
        return subAgentTask;
    }

    public void setSubAgentTask(String subAgentTask) {
        this.subAgentTask = subAgentTask;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }
}
