package com.abassistant.executor.storage;

import java.util.HashMap;
import java.util.Map;

/** Log/API view of an execution event with a string {@code type} to preserve unknown/legacy values. */
public class ExecutionEventRecord {
  private String workflowId;
  private long timestampMs;
  private String type;
  private String message;
  private Map<String, Object> payload = new HashMap<String, Object>();
  private Boolean terminal;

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

  public String getType() {
    return type;
  }

  public void setType(String type) {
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

  public Boolean getTerminal() {
    return terminal;
  }

  public void setTerminal(Boolean terminal) {
    this.terminal = terminal;
  }
}

