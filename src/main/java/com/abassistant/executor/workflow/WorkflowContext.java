package com.abassistant.executor.workflow;

import com.abassistant.memory.model.MemoryContext;
import java.util.ArrayList;
import java.util.List;

/**
 * Unified execution context for a Workflow session.
 * One Session = One Workflow = One Context.
 *
 * <p>This context is maintained as Workflow state and persists across
 * the entire session lifecycle.
 *
 * <p>Contains:
 * <ul>
 *   <li>sessionId - identifies the user session</li>
 *   <li>workflowId - identifies the workflow instance</li>
 *   <li>memoryContext - enriched context from MemoryService (conversation history, semantic memory, etc.)</li>
 *   <li>executionHistory - tool execution results from current Plan-Act Loop iteration</li>
 *   <li>nestingLevel - SubAgent nesting level (0 = main loop, 1 = sub-agent loop)</li>
 * </ul>
 *
 * <p>Note: conversation history is stored in MemoryContext.recent, not as a separate field.
 */
public class WorkflowContext {
    private String sessionId;
    private String workflowId;
    private MemoryContext memoryContext;

    // Plan-Act Loop state - cleared on each new message
    private final List<com.abassistant.executor.loop.ToolExecutionResult> executionHistory = new ArrayList<>();

    // SubAgent nesting level (0 = main loop, 1 = sub-agent loop)
    private int nestingLevel = 0;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getWorkflowId() {
        return workflowId;
    }

    public void setWorkflowId(String workflowId) {
        this.workflowId = workflowId;
    }

    public MemoryContext getMemoryContext() {
        return memoryContext;
    }

    public void setMemoryContext(MemoryContext memoryContext) {
        this.memoryContext = memoryContext;
    }

    public List<com.abassistant.executor.loop.ToolExecutionResult> getExecutionHistory() {
        return executionHistory;
    }

    public int getNestingLevel() {
        return nestingLevel;
    }

    public void setNestingLevel(int nestingLevel) {
        this.nestingLevel = nestingLevel;
    }

    /**
     * Clear execution history (called at start of each Plan-Act Loop iteration).
     */
    public void clearExecutionHistory() {
        executionHistory.clear();
    }

    /**
     * Create a child context for SubAgent execution.
     * Child context shares the same sessionId but has incremented nesting level.
     */
    public WorkflowContext createChildContext() {
        WorkflowContext child = new WorkflowContext();
        child.sessionId = this.sessionId;
        child.workflowId = this.workflowId; // Same workflow
        child.memoryContext = this.memoryContext;
        child.nestingLevel = this.nestingLevel + 1;

        // Child starts with empty history (main loop history remains in parent)
        // Results will be merged back when child completes
        return child;
    }
}
