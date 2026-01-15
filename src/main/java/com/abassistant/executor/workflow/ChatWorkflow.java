package com.abassistant.executor.workflow;

import com.abassistant.planner.model.ChatRequest;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import io.temporal.workflow.SignalMethod;
import java.util.Map;

@WorkflowInterface
public interface ChatWorkflow {
  @WorkflowMethod
  ChatExecutionResult run(ChatRequest request);

  @SignalMethod
  void userReply(String message, Map<String, Object> context, Map<String, Object> metadata);

  @SignalMethod
  void pause(String reason);

  @SignalMethod
  void resume();

  @SignalMethod
  void cancel(String reason);
}
