package com.abassistant.controller.executor;

import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventBus;
import com.abassistant.executor.event.ExecutionEventPublisher;
import com.abassistant.executor.event.ExecutionEventType;
import com.abassistant.config.TemporalProperties;
import com.abassistant.executor.workflow.ChatWorkflow;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import com.abassistant.planner.model.ChatRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowOptions;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public class ChatExecutionController {
  private final ObjectProvider<WorkflowClient> workflowClientProvider;
  private final TemporalProperties temporalProperties;
  private final ExecutionEventBus eventBus;
  private final ExecutionEventPublisher eventPublisher;
  private final ExecutorService sseExecutor;

  public ChatExecutionController(
      ObjectProvider<WorkflowClient> workflowClientProvider,
      TemporalProperties temporalProperties,
      ExecutionEventBus eventBus,
      ExecutionEventPublisher eventPublisher,
      ExecutorService sseExecutor) {
    this.workflowClientProvider = workflowClientProvider;
    this.temporalProperties = temporalProperties;
    this.eventBus = eventBus;
    this.eventPublisher = eventPublisher;
    this.sseExecutor = sseExecutor;
  }

  @PostMapping(value = {"/chat", "/chat/stream"}, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public SseEmitter chatStream(@RequestBody ChatRequest request) {
    if (!temporalProperties.isEnabled()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Temporal is disabled");
    }

    WorkflowClient workflowClient = workflowClientProvider.getIfAvailable();
    if (workflowClient == null) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Temporal client is not available");
    }

    String workflowId = buildWorkflowId(request);
    BlockingQueue<ExecutionEvent> queue = eventBus.subscribe(workflowId);

    WorkflowOptions options =
        WorkflowOptions.newBuilder()
            .setWorkflowId(workflowId)
            .setTaskQueue(temporalProperties.getTaskQueue())
            .setWorkflowIdReusePolicy(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_ALLOW_DUPLICATE)
            .build();
    ChatWorkflow stub = workflowClient.newWorkflowStub(ChatWorkflow.class, options);

    WorkflowExecution execution = null;
    boolean startedNew = false;
    try {
      execution = WorkflowClient.start(stub::run, request);
      startedNew = true;
    } catch (WorkflowExecutionAlreadyStarted ignored) {
      // Existing workflow (likely waiting for user input). Continue by signaling on the same endpoint.
      stub.userReply(request.getMessage(), request.getContext(), request.getMetadata());
    }

    ExecutionEvent attached =
        ExecutionEvent.of(
            workflowId,
            ExecutionEventType.WORKFLOW_ATTACHED,
            startedNew ? "workflow started" : "workflow attached");
    attached.getPayload().put("workflowId", workflowId);
    attached.getPayload().put("mode", startedNew ? "start" : "signal");
    if (execution != null) {
      attached.getPayload().put("runId", execution.getRunId());
    }
    eventPublisher.emit(attached);

    SseEmitter emitter = new SseEmitter(temporalProperties.getSseTimeoutMs());
    sseExecutor.execute(() -> streamEvents(emitter, workflowId, queue));
    emitter.onCompletion(() -> eventBus.unsubscribe(workflowId, queue));
    emitter.onTimeout(() -> eventBus.unsubscribe(workflowId, queue));
    return emitter;
  }

  private void streamEvents(SseEmitter emitter, String workflowId, BlockingQueue<ExecutionEvent> queue) {
    try {
      while (true) {
        ExecutionEvent event = queue.poll(30, TimeUnit.SECONDS);
        if (event == null) {
          continue;
        }
        try {
          if (shouldSendToSse(event)) {
            emitter.send(SseEmitter.event().name(event.getType().name()).data(event));
          }
        } catch (IOException io) {
          emitter.completeWithError(io);
          return;
        }
        if (event.isTerminal()) {
          emitter.complete();
          return;
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      emitter.completeWithError(e);
    } catch (Exception e) {
      emitter.completeWithError(e);
    } finally {
      eventBus.unsubscribe(workflowId, queue);
    }
  }

  private static boolean shouldSendToSse(ExecutionEvent event) {
    if (event == null || event.getType() == null) {
      return false;
    }
    ExecutionEventType t = event.getType();
    // Keep SSE concise: surface only user-facing milestones and key artifacts.
    // Full detail remains available via `ExecutionEventLog` + sessions console.
    return t == ExecutionEventType.WORKFLOW_ATTACHED
        || t == ExecutionEventType.WORKFLOW_PAUSED
        || t == ExecutionEventType.WORKFLOW_RESUMED
        || t == ExecutionEventType.WORKFLOW_CANCELLED
        || t == ExecutionEventType.USER_MESSAGE
        || t == ExecutionEventType.USER_REPLY_RECEIVED
        || t == ExecutionEventType.PLAN_CREATED
        || t == ExecutionEventType.TOOL_CALL
        || t == ExecutionEventType.TOOL_RESULT
        || t == ExecutionEventType.NEED_USER_INPUT
        || t == ExecutionEventType.COMPLETED
        || t == ExecutionEventType.ERROR;
  }

  private static String buildWorkflowId(ChatRequest request) {
    String requested = request == null ? null : request.getWorkflowId();
    if (requested != null && !requested.trim().isEmpty()) {
      String wid = requested.trim();
      if (!wid.startsWith("chat-")) {
        wid = "chat-" + wid;
      }
      return sanitizeId(wid);
    }

    String sessionId = request == null ? null : request.getSessionId();
    if (sessionId == null || sessionId.trim().isEmpty()) {
      return "chat-" + UUID.randomUUID();
    }

    // One session can have multiple workflows (one per /chat run). We encode it as:
    //   chat-{sessionId}--{uuid}
    // SessionIdUtil.fromWorkflowId(...) will extract the prefix part as sessionId.
    return "chat-" + sanitizeId(sessionId.trim()) + "--" + UUID.randomUUID();
  }

  private static String sanitizeId(String value) {
    if (value == null) {
      return "";
    }
    return value.replaceAll("[^a-zA-Z0-9._-]", "_");
  }
}
