package com.abassistant.executor.workflow;

import com.abassistant.context.ChatContextBuilder;
import com.abassistant.planner.Plan;
import com.abassistant.planner.model.ChatRequest;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

public class ChatWorkflowImpl implements ChatWorkflow {
  private final ChatExecutionActivities activities =
      Workflow.newActivityStub(
          ChatExecutionActivities.class,
          ActivityOptions.newBuilder()
              .setStartToCloseTimeout(Duration.ofMinutes(5))
              .setRetryOptions(RetryOptions.newBuilder().setMaximumAttempts(2).build())
              .build());

  private boolean hasPendingReply;
  private String pendingMessage;
  private Map<String, Object> pendingContext;
  private Map<String, Object> pendingMetadata;

  private boolean paused;
  private String pauseReason;

  private boolean cancelled;
  private String cancelReason;

  @Override
  public ChatExecutionResult run(ChatRequest request) {
    String workflowId = Workflow.getInfo().getWorkflowId();
    try {
      if (!checkpoint(workflowId, "before_planning")) {
        return buildCancelled(workflowId);
      }
      Plan plan = activities.plan(workflowId, request);

      Map<String, Object> toolResults = new HashMap<String, Object>();
      int nextIndex = 0;

      String initialMessage = request == null ? "" : safe(request.getMessage());
      String messageForExecution = initialMessage;
      ChatRequest current = request;

      while (true) {
        if (!checkpoint(workflowId, "before_step_" + nextIndex)) {
          return buildCancelled(workflowId);
        }
        ChatExecutionResult result = activities.execute(workflowId, current, plan, nextIndex, toolResults);
        if (result != null && result.getToolResults() != null) {
          toolResults = result.getToolResults();
        }
        nextIndex = result == null ? nextIndex : result.getNextStepIndex();

        if (result == null) {
          ChatExecutionResult failed = new ChatExecutionResult();
          failed.setWorkflowId(workflowId);
          failed.setStatus(com.abassistant.executor.ExecutionStatus.FAILED);
          return failed;
        }

        if (result.getStatus() == com.abassistant.executor.ExecutionStatus.RUNNING) {
          current = current == null ? request : current;
          continue;
        }

        if (result.getStatus() == com.abassistant.executor.ExecutionStatus.NEED_USER_INPUT) {
          Workflow.await(() -> hasPendingReply || cancelled);
          if (cancelled) {
            return buildCancelled(workflowId);
          }
          hasPendingReply = false;

          String reply = safe(pendingMessage);
          if (!reply.isEmpty()) {
            messageForExecution = messageForExecution + "\n\nUser follow-up:\n" + reply;
          }

          ChatRequest updated =
              ChatContextBuilder.mergeForContinuation(
                  current, initialMessage, messageForExecution, reply, pendingContext, pendingMetadata);
          activities.emitEvent(workflowId, "USER_REPLY_RECEIVED", reply);
          current = updated;
          continue;
        }

        return result;
      }
    } catch (Exception e) {
      activities.emitEvent(workflowId, "ERROR", String.valueOf(e.getMessage()));
      ChatExecutionResult failed = new ChatExecutionResult();
      failed.setWorkflowId(workflowId);
      failed.setStatus(com.abassistant.executor.ExecutionStatus.FAILED);
      return failed;
    }
  }

  @Override
  public void userReply(String message, Map<String, Object> context, Map<String, Object> metadata) {
    this.pendingMessage = message;
    this.pendingContext = context;
    this.pendingMetadata = metadata;
    this.hasPendingReply = true;
  }

  @Override
  public void pause(String reason) {
    this.pauseReason = safe(reason);
    this.paused = true;
  }

  @Override
  public void resume() {
    this.paused = false;
    this.pauseReason = "";
  }

  @Override
  public void cancel(String reason) {
    this.cancelled = true;
    this.cancelReason = safe(reason);
  }

  private boolean checkpoint(String workflowId, String checkpoint) {
    // Yield to let signal handlers run before checking flags.
    Workflow.sleep(Duration.ZERO);

    if (cancelled) {
      return false;
    }

    if (!paused) {
      return true;
    }

    String msg = "paused";
    if (checkpoint != null && !checkpoint.trim().isEmpty()) {
      msg = msg + " at " + checkpoint.trim();
    }
    if (pauseReason != null && !pauseReason.trim().isEmpty()) {
      msg = msg + " (" + pauseReason.trim() + ")";
    }
    activities.emitEvent(workflowId, "WORKFLOW_PAUSED", msg);

    Workflow.await(() -> !paused || cancelled);
    if (cancelled) {
      return false;
    }

    activities.emitEvent(workflowId, "WORKFLOW_RESUMED", "resumed");
    return true;
  }

  private ChatExecutionResult buildCancelled(String workflowId) {
    activities.emitEvent(workflowId, "WORKFLOW_CANCELLED", safe(cancelReason));
    ChatExecutionResult out = new ChatExecutionResult();
    out.setWorkflowId(workflowId);
    out.setStatus(com.abassistant.executor.ExecutionStatus.CANCELLED);
    return out;
  }

  private static String safe(String value) {
    return value == null ? "" : value;
  }
}
