package com.abassistant.executor.workflow;

import com.abassistant.executor.ExecutionStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks active workflow state for each session.
 * Frontend doesn't need to know workflowId - backend automatically manages it.
 */
@Component
public class SessionWorkflowTracker {
    private static final Logger log = LoggerFactory.getLogger(SessionWorkflowTracker.class);

    /**
     * Session state tracking
     * Key: sessionId
     * Value: SessionState containing active workflowId and status
     */
    private final Map<String, SessionState> sessionStates = new ConcurrentHashMap<>();

    /**
     * Register or update a session's workflow state.
     */
    public void updateSessionState(String sessionId, String workflowId, ExecutionStatus status) {
        if (sessionId == null || sessionId.isEmpty()) {
            return;
        }
        SessionState state = sessionStates.computeIfAbsent(sessionId, k -> new SessionState());
        state.workflowId = workflowId;
        state.status = status;
        state.lastUpdated = System.currentTimeMillis();
        log.debug("Updated session state: sessionId={}, workflowId={}, status={}",
            sessionId, workflowId, status);
    }

    /**
     * Get the active workflow ID for a session.
     * Returns null if no active workflow or workflow is completed/failed.
     */
    public String getActiveWorkflowId(String sessionId) {
        if (sessionId == null || sessionId.isEmpty()) {
            return null;
        }
        SessionState state = sessionStates.get(sessionId);
        if (state == null) {
            return null;
        }

        // Check if workflow is still active (not completed or failed)
        if (state.status == ExecutionStatus.COMPLETED || state.status == ExecutionStatus.FAILED) {
            log.debug("Workflow is terminal: sessionId={}, workflowId={}, status={}",
                sessionId, state.workflowId, state.status);
            return null;
        }

        // Check for stale state (older than 1 hour)
        long age = System.currentTimeMillis() - state.lastUpdated;
        if (age > 3600000) { // 1 hour
            log.debug("Workflow state is stale: sessionId={}, workflowId={}, age={}ms",
                sessionId, state.workflowId, age);
            sessionStates.remove(sessionId);
            return null;
        }

        return state.workflowId;
    }

    /**
     * Clear session state (e.g., when workflow is completed/failed).
     */
    public void clearSessionState(String sessionId) {
        if (sessionId != null) {
            sessionStates.remove(sessionId);
            log.debug("Cleared session state: sessionId={}", sessionId);
        }
    }

    /**
     * Session state holder.
     */
    private static class SessionState {
        String workflowId;
        ExecutionStatus status;
        long lastUpdated;
    }
}
