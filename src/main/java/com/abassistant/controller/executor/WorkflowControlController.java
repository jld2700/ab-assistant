package com.abassistant.controller.executor;

import com.abassistant.config.TemporalProperties;
import com.abassistant.executor.workflow.ChatWorkflow;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Debug-only workflow control endpoints.
 *
 * <p>These endpoints send Temporal signals to an existing workflow execution. They do not start a
 * workflow.
 */
@RestController
public class WorkflowControlController {
  private final ObjectProvider<WorkflowClient> workflowClientProvider;
  private final TemporalProperties temporalProperties;

  public WorkflowControlController(
      ObjectProvider<WorkflowClient> workflowClientProvider, TemporalProperties temporalProperties) {
    this.workflowClientProvider = workflowClientProvider;
    this.temporalProperties = temporalProperties;
  }

  @PostMapping(path = "/api/debug/workflows/pause")
  public void pause(@RequestBody WorkflowControlRequest request) {
    ChatWorkflow stub = stubFor(request);
    try {
      stub.pause(request == null ? "" : request.getReason());
    } catch (WorkflowNotFoundException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "workflow not found");
    }
  }

  @PostMapping(path = "/api/debug/workflows/resume")
  public void resume(@RequestBody WorkflowControlRequest request) {
    ChatWorkflow stub = stubFor(request);
    try {
      stub.resume();
    } catch (WorkflowNotFoundException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "workflow not found");
    }
  }

  @PostMapping(path = "/api/debug/workflows/cancel")
  public void cancel(@RequestBody WorkflowControlRequest request) {
    ChatWorkflow stub = stubFor(request);
    try {
      stub.cancel(request == null ? "" : request.getReason());
    } catch (WorkflowNotFoundException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "workflow not found");
    }
  }

  private ChatWorkflow stubFor(WorkflowControlRequest request) {
    if (!temporalProperties.isEnabled()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Temporal is disabled");
    }

    WorkflowClient workflowClient = workflowClientProvider.getIfAvailable();
    if (workflowClient == null) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Temporal client is not available");
    }

    String workflowId = request == null ? null : request.getWorkflowId();
    if (workflowId == null || workflowId.trim().isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "workflowId is required");
    }

    WorkflowOptions options =
        WorkflowOptions.newBuilder()
            .setWorkflowId(workflowId.trim())
            .setTaskQueue(temporalProperties.getTaskQueue())
            .build();
    return workflowClient.newWorkflowStub(ChatWorkflow.class, options);
  }
}

