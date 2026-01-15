package com.abassistant.memory.model;

import com.fasterxml.jackson.annotation.JsonSetter;
import java.util.ArrayList;
import java.util.List;

public class SessionMemory {
  private String ownerId;
  private String sessionId;
  private long version;
  private long updatedAt;
  private List<SessionMessage> messages = new ArrayList<SessionMessage>();
  private List<SessionMessage> initialMessages = new ArrayList<SessionMessage>();
  private List<SessionMessage> recentMessages = new ArrayList<SessionMessage>();
  private MiddleSummary middleSummary;
  private LastEventCursor lastEventCursor;

  public String getOwnerId() {
    return ownerId;
  }

  public void setOwnerId(String ownerId) {
    this.ownerId = ownerId;
  }

  public String getSessionId() {
    return sessionId;
  }

  public void setSessionId(String sessionId) {
    this.sessionId = sessionId;
  }

  public long getVersion() {
    return version;
  }

  public void setVersion(long version) {
    this.version = version;
  }

  public long getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(long updatedAt) {
    this.updatedAt = updatedAt;
  }

  public List<SessionMessage> getInitialMessages() {
    return initialMessages;
  }

  public void setInitialMessages(List<SessionMessage> initialMessages) {
    this.initialMessages = initialMessages == null ? new ArrayList<SessionMessage>() : initialMessages;
  }

  public List<SessionMessage> getRecentMessages() {
    return recentMessages;
  }

  public void setRecentMessages(List<SessionMessage> recentMessages) {
    this.recentMessages = recentMessages == null ? new ArrayList<SessionMessage>() : recentMessages;
  }

  public List<SessionMessage> getMessages() {
    return messages;
  }

  public void setMessagesFull(List<SessionMessage> messages) {
    this.messages = messages == null ? new ArrayList<SessionMessage>() : messages;
  }

  /**
   * Legacy compatibility: older persisted SessionMemory used a single {@code messages[]} field.
   *
   * <p>When loading old data, map it into {@code initialMessages} (first 3) and {@code recentMessages}
   * (next up to 20). The rest is dropped because the new model relies on {@code middleSummary} to
   * hold compressed history.
   */
  @JsonSetter("messages")
  public void setMessages(List<SessionMessage> messages) {
    if (messages == null || messages.isEmpty()) {
      return;
    }
    this.messages = messages;
    if (this.initialMessages == null) {
      this.initialMessages = new ArrayList<SessionMessage>();
    }
    if (this.recentMessages == null) {
      this.recentMessages = new ArrayList<SessionMessage>();
    }
    if (!this.initialMessages.isEmpty() || !this.recentMessages.isEmpty()) {
      return;
    }

    for (SessionMessage m : messages) {
      if (m == null) {
        continue;
      }
      if (this.initialMessages.size() < 3) {
        this.initialMessages.add(m);
        continue;
      }
      if (this.recentMessages.size() < 20) {
        this.recentMessages.add(m);
      }
    }
  }

  public MiddleSummary getMiddleSummary() {
    return middleSummary;
  }

  public void setMiddleSummary(MiddleSummary middleSummary) {
    this.middleSummary = middleSummary;
  }

  public LastEventCursor getLastEventCursor() {
    return lastEventCursor;
  }

  public void setLastEventCursor(LastEventCursor lastEventCursor) {
    this.lastEventCursor = lastEventCursor;
  }

  public static class SessionMessage {
    private String role;
    private String text;
    private long ts;

    public String getRole() {
      return role;
    }

    public void setRole(String role) {
      this.role = role;
    }

    public String getText() {
      return text;
    }

    public void setText(String text) {
      this.text = text;
    }

    public long getTs() {
      return ts;
    }

    public void setTs(long ts) {
      this.ts = ts;
    }
  }

  public static class LastEventCursor {
    private String workflowId;
    private long timestampMs;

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
  }
}
