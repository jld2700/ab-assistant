package com.abassistant.executor.loop;

import java.util.Map;

/**
 * Result of a tool execution in the Plan-Act Loop.
 */
public class ToolExecutionResult {
    private String toolName;
    private Map<String, Object> toolArgs;
    private Map<String, Object> result;
    private Long timestamp;

    public ToolExecutionResult() {
        this.timestamp = System.currentTimeMillis();
    }

    public ToolExecutionResult(String toolName, Map<String, Object> toolArgs, Map<String, Object> result) {
        this.toolName = toolName;
        this.toolArgs = toolArgs;
        this.result = result;
        this.timestamp = System.currentTimeMillis();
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

    public Map<String, Object> getResult() {
        return result;
    }

    public void setResult(Map<String, Object> result) {
        this.result = result;
    }

    public Long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Long timestamp) {
        this.timestamp = timestamp;
    }
}
