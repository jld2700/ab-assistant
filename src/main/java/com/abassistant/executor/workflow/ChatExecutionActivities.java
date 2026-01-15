package com.abassistant.executor.workflow;

import com.abassistant.planner.Plan;
import com.abassistant.planner.model.ChatRequest;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.Map;

@ActivityInterface
public interface ChatExecutionActivities {
  @ActivityMethod
  void emitEvent(String workflowId, String type, String message);

  @ActivityMethod
  Plan plan(String workflowId, ChatRequest request);

  @ActivityMethod
  ChatExecutionResult execute(
      String workflowId, ChatRequest request, Plan plan, int startIndex, Map<String, Object> toolResults);
}
