package com.abassistant.controller.executor;

import com.abassistant.executor.ExecutionStatus;
import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventBus;
import com.abassistant.executor.event.ExecutionEventPublisher;
import com.abassistant.executor.event.ExecutionEventType;
import com.abassistant.config.TemporalProperties;
import com.abassistant.executor.workflow.ChatWorkflow;
import com.abassistant.executor.workflow.SessionWorkflowTracker;
import com.abassistant.memory.MemoryService;
import com.abassistant.memory.SessionIdUtil;
import com.abassistant.memory.model.MemoryContext;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import com.abassistant.planner.model.ChatRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Entity Workflow chat execution controller.
 *
 * One workflow per entire session (not per query).
 * - First message: Signal-With-Start to create workflow
 * - Subsequent messages: Send signal to existing workflow
 * - Workflow never ends until session closed
 *
 * Frontend sends all requests to the same endpoint.
 * Backend automatically decides whether to start new workflow or signal existing one.
 */
@RestController
public class ChatExecutionController {
  private static final Logger log = LoggerFactory.getLogger(ChatExecutionController.class);

  private final ObjectProvider<WorkflowClient> workflowClientProvider;
  private final TemporalProperties temporalProperties;
  private final ExecutionEventBus eventBus;
  private final ExecutionEventPublisher eventPublisher;
  private final ExecutorService sseExecutor;
  private final SessionWorkflowTracker sessionTracker;
  private final MemoryService memoryService;

  public ChatExecutionController(
      ObjectProvider<WorkflowClient> workflowClientProvider,
      TemporalProperties temporalProperties,
      ExecutionEventBus eventBus,
      ExecutionEventPublisher eventPublisher,
      ExecutorService sseExecutor,
      SessionWorkflowTracker sessionTracker,
      MemoryService memoryService) {
    this.workflowClientProvider = workflowClientProvider;
    this.temporalProperties = temporalProperties;
    this.eventBus = eventBus;
    this.eventPublisher = eventPublisher;
    this.sseExecutor = sseExecutor;
    this.sessionTracker = sessionTracker;
    this.memoryService = memoryService;
  }

  /**
   * Unified chat endpoint for Entity Workflow pattern.
   *
   * Entity Workflow Lifecycle:
   * - New session: Signal-With-Start (create workflow + send first message)
   * - Existing session: Send signal to existing workflow
   * - Workflow runs forever until closeSession signal received
   *
   * Frontend doesn't need to know about workflowId - just send sessionId and message.
   */
  @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public SseEmitter chat(@RequestBody ChatRequest request) {
    if (!temporalProperties.isEnabled()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Temporal is disabled");
    }

    WorkflowClient workflowClient = workflowClientProvider.getIfAvailable();
    if (workflowClient == null) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Temporal client is not available");
    }

    String sessionId = request.getSessionId();
    if (sessionId == null || sessionId.trim().isEmpty()) {
      // Generate new session ID if not provided
      sessionId = UUID.randomUUID().toString();
      request.setSessionId(sessionId);
    }
    final String finalSessionId = sessionId;  // effectively final for lambda

    // Build workflow ID from session ID (deterministic)
    final String workflowId = SessionIdUtil.toWorkflowId(finalSessionId);

    // Subscribe to events before starting/signaling workflow
    BlockingQueue<ExecutionEvent> queue = eventBus.subscribe(workflowId);

    // Build MemoryContext from session state
    MemoryContext memoryContext = memoryService.buildMemoryContext(finalSessionId, request.getMessage());

    // For Entity Workflow: Always try to signal first.
    // If workflow doesn't exist, catch exception and create it.
    try {
      // Try to signal existing workflow
      log.info("Attempting to signal workflow: sessionId={}, workflowId={}", sessionId, workflowId);

      ChatWorkflow signalStub = workflowClient.newWorkflowStub(ChatWorkflow.class, workflowId);

      // First update context, then send message
      Map<String, Object> contextData = new HashMap<>();
      contextData.put("memoryContext", memoryContext);
      signalStub.updateContext(contextData);
      signalStub.chatMessage(request.getMessage(), request.getContext());

      // If we get here, signal was sent successfully
      log.info("Signal sent to existing workflow: sessionId={}, workflowId={}", sessionId, workflowId);

      // Publish event
      ExecutionEvent signalEvent =
          ExecutionEvent.of(workflowId, ExecutionEventType.USER_MESSAGE, "Message sent to existing workflow");
      signalEvent.getPayload().put("sessionId", finalSessionId);
      signalEvent.getPayload().put("workflowId", workflowId);
      signalEvent.getPayload().put("mode", "signal");
      eventPublisher.emit(signalEvent);

    } catch (io.temporal.client.WorkflowNotFoundException e) {
      // Workflow doesn't exist, create it
      log.info("Workflow not found, creating new workflow: sessionId={}, workflowId={}", finalSessionId, workflowId);

      WorkflowOptions options =
          WorkflowOptions.newBuilder()
              .setWorkflowId(workflowId)
              .setTaskQueue(temporalProperties.getTaskQueue())
              .setWorkflowIdReusePolicy(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_ALLOW_DUPLICATE)
              .build();

      ChatWorkflow stub = workflowClient.newWorkflowStub(ChatWorkflow.class, options);
      WorkflowExecution execution = WorkflowClient.start(stub::run, finalSessionId);

      // Send the first signal
      ChatWorkflow signalStub = workflowClient.newWorkflowStub(ChatWorkflow.class, workflowId);

      // First update context, then send message
      Map<String, Object> contextData = new HashMap<>();
      contextData.put("memoryContext", memoryContext);
      signalStub.updateContext(contextData);
      signalStub.chatMessage(request.getMessage(), request.getContext());

      // Track session state
      sessionTracker.updateSessionState(finalSessionId, workflowId, ExecutionStatus.RUNNING);

      // Publish WORKFLOW_ATTACHED event
      ExecutionEvent attached =
          ExecutionEvent.of(
              workflowId,
              ExecutionEventType.WORKFLOW_ATTACHED,
              "Entity workflow started");
      attached.getPayload().put("sessionId", finalSessionId);
      attached.getPayload().put("workflowId", workflowId);
      attached.getPayload().put("runId", execution.getRunId());
      eventPublisher.emit(attached);
    }

    // Create SSE emitter for streaming events
    SseEmitter emitter = new SseEmitter(temporalProperties.getSseTimeoutMs());
    sseExecutor.execute(() -> streamEvents(emitter, workflowId, queue, finalSessionId));

    final String finalWorkflowId = workflowId;
    emitter.onCompletion(() -> {
      eventBus.unsubscribe(finalWorkflowId, queue);
      // Don't clear session state - Entity workflow continues running
    });
    emitter.onTimeout(() -> {
      eventBus.unsubscribe(finalWorkflowId, queue);
    });

    return emitter;
  }

  private void streamEvents(
      SseEmitter emitter,
      String workflowId,
      BlockingQueue<ExecutionEvent> queue,
      String sessionId
  ) {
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

          // Update session state based on terminal events
          if (event.getType() == ExecutionEventType.COMPLETED) {
            sessionTracker.updateSessionState(sessionId, workflowId, ExecutionStatus.COMPLETED);
          } else if (event.getType() == ExecutionEventType.ERROR) {
            sessionTracker.updateSessionState(sessionId, workflowId, ExecutionStatus.FAILED);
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
        || t == ExecutionEventType.WORKFLOW_WAITING_USER
        || t == ExecutionEventType.USER_MESSAGE
        || t == ExecutionEventType.USER_REPLY_RECEIVED
        || t == ExecutionEventType.LOOP_STARTED
        || t == ExecutionEventType.LOOP_ITERATION
        || t == ExecutionEventType.LOOP_DECISION
        || t == ExecutionEventType.PLAN_CREATED
        || t == ExecutionEventType.TOOL_CALL
        || t == ExecutionEventType.TOOL_RESULT
        || t == ExecutionEventType.NEED_USER_INPUT
        || t == ExecutionEventType.TASK_COMPLETED
        || t == ExecutionEventType.COMPLETED
        || t == ExecutionEventType.ERROR;
  }

}
