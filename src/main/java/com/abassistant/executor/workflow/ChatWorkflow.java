package com.abassistant.executor.workflow;

import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.util.Map;

/**
 * Entity Workflow pattern for chat sessions.
 * One workflow per entire session - runs forever until session closed.
 * Uses Signal-With-Start for first message, then Signals for subsequent messages.
 */
@WorkflowInterface
public interface ChatWorkflow {
  /**
   * Main workflow method - runs forever until session closed.
   * Never returns - uses Continue-As-New when Event History approaches limits.
   */
  @WorkflowMethod
  void run(String sessionId);

  /**
   * Signal for incoming user messages.
   * Used for both first message (Signal-With-Start) and subsequent messages.
   */
  @SignalMethod
  void chatMessage(String message, Map<String, Object> userParams);

  /**
   * Signal to update workflow context with latest memory data.
   * Called by Controller before sending chatMessage to ensure workflow has latest state.
   */
  @SignalMethod
  void updateContext(Map<String, Object> contextData);

  /**
   * Signal to close the session and terminate the workflow.
   */
  @SignalMethod
  void closeSession();

  /**
   * Query to get current session state.
   * Returns snapshot of conversation history, current status, etc.
   */
  @QueryMethod
  ChatSessionState getSessionState();

  @SignalMethod
  void pause(String reason);

  @SignalMethod
  void resume();

  @SignalMethod
  void cancel(String reason);
}
