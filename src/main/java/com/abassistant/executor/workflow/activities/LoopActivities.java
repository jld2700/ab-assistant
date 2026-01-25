package com.abassistant.executor.workflow.activities;

import com.abassistant.executor.loop.ToolCallDecision;
import com.abassistant.executor.loop.ToolExecutionResult;
import com.abassistant.executor.loop.LoopPlanner;
import com.abassistant.memory.model.MemoryContext;
import com.abassistant.tool.web.TavilyWebSearchClient;
import com.abassistant.tool.web.TavilyWebSearchClient.TavilyWebSearchResponse;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Activities for the Plan-Act Loop.
 * Each activity performs a single, atomic operation that can be retried independently.
 *
 * <p>Only I/O operations that require retry should be Activities.
 * Loop-specific operations only - use CommonActivities for general utilities.
 */
@ActivityInterface
public interface LoopActivities {

    @ActivityMethod
    ToolCallDecision decideAction(
        String workflowId,
        String userQuery,
        List<ToolExecutionResult> executionHistory,
        MemoryContext memoryContext,
        List<String> conversationHistory
    );

    @ActivityMethod
    Map<String, Object> executeTool(
        String workflowId,
        String toolName,
        Map<String, Object> toolArgs
    );
}

/**
 * Implementation of LoopActivities.
 */
@Component
class LoopActivitiesImpl implements LoopActivities {
    private static final Logger log = LoggerFactory.getLogger(LoopActivitiesImpl.class);

    private final LoopPlanner loopPlanner;
    private final TavilyWebSearchClient tavilyWebSearchClient;

    public LoopActivitiesImpl(
            LoopPlanner loopPlanner,
            TavilyWebSearchClient tavilyWebSearchClient) {
        this.loopPlanner = loopPlanner;
        this.tavilyWebSearchClient = tavilyWebSearchClient;

        log.info("LoopActivitiesImpl constructed: loopPlanner={}, tavilyWebSearchClient={}",
            loopPlanner != null, tavilyWebSearchClient != null);

        if (loopPlanner == null) {
            log.error("loopPlanner is null!");
        }
        if (tavilyWebSearchClient == null) {
            log.error("tavilyWebSearchClient is null!");
        }
    }

    @Override
    public ToolCallDecision decideAction(
            String workflowId,
            String userQuery,
            List<ToolExecutionResult> executionHistory,
            MemoryContext memoryContext,
            List<String> conversationHistory
    ) {
        log.info("LoopActivities.decideAction: workflowId={}, userQuery={}", workflowId, userQuery);
        return loopPlanner.decideNextAction(userQuery, executionHistory, memoryContext, conversationHistory, workflowId, null);
    }

    @Override
    public Map<String, Object> executeTool(String workflowId, String toolName, Map<String, Object> toolArgs) {
        log.info("LoopActivities.executeTool: workflowId={}, toolName={}", workflowId, toolName);

        if ("web_search".equals(toolName)) {
            String query = toolArgs != null ? (String) toolArgs.get("query") : null;
            if (query == null || query.trim().isEmpty()) {
                Map<String, Object> error = new HashMap<>();
                error.put("error", "Missing query parameter");
                return error;
            }

            TavilyWebSearchResponse response = tavilyWebSearchClient.search(query, null);

            Map<String, Object> result = new HashMap<>();
            result.put("toolName", "web_search");
            result.put("provider", "tavily");
            result.put("query", response.getQuery());
            result.put("results", response.getResults());
            result.put("topK", response.getTopK());

            return result;
        } else {
            Map<String, Object> error = new HashMap<>();
            error.put("error", "Unknown tool: " + toolName);
            return error;
        }
    }
}
