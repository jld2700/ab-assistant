package com.abassistant.executor.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.HashMap;
import java.util.Map;

public class ExecutionEvent {
  private String workflowId;
  private long timestampMs;
  private ExecutionEventType type;
  private String message;
  private Map<String, Object> payload = new HashMap<String, Object>();

  public static ExecutionEvent of(String workflowId, ExecutionEventType type, String message) {
    ExecutionEvent e = new ExecutionEvent();
    e.setWorkflowId(workflowId);
    e.setTimestampMs(System.currentTimeMillis());
    e.setType(type);
    e.setMessage(message);
    return e;
  }

  public String getWorkflowId() {
    return workflowId;
  }

  public void setWorkflowId(String workflowId) {
    this.workflowId = workflowId;
  }

  public long getTimestampMs() {
    return timestampMs;
  }

  public void setTimestampMs(long timestampMs) {
    this.timestampMs = timestampMs;
  }

  public ExecutionEventType getType() {
    return type;
  }

  public void setType(ExecutionEventType type) {
    this.type = type;
  }

  public String getMessage() {
    return message;
  }

  public void setMessage(String message) {
    this.message = message;
  }

  public Map<String, Object> getPayload() {
    return payload;
  }

  public void setPayload(Map<String, Object> payload) {
    this.payload = payload;
  }

  @JsonIgnore
  public boolean isTerminal() {
    return type == ExecutionEventType.COMPLETED
        || type == ExecutionEventType.NEED_USER_INPUT
        || type == ExecutionEventType.WORKFLOW_CANCELLED
        || type == ExecutionEventType.ERROR;
  }
}
