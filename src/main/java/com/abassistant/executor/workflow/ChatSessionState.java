package com.abassistant.executor.workflow;

import com.abassistant.executor.ExecutionStatus;
import java.time.Instant;

/**
 * Session state snapshot returned by Query method.
 * Provides current state of the chat session without modifying workflow.
 *
 * Note: Conversation history is stored in MemoryService and not included here
 * to avoid stale data. Use MemoryService to retrieve conversation history if needed.
 */
public class ChatSessionState {
  private String sessionId;
  private String workflowId;
  private ExecutionStatus status;
  private Instant createdAt;
  private Instant lastActivityAt;
  private int totalIterations;
  private int messagesProcessed;
  private boolean paused;
  private boolean cancelled;

  public String getSessionId() {
    return sessionId;
  }

  public void setSessionId(String sessionId) {
    this.sessionId = sessionId;
  }

  public String getWorkflowId() {
    return workflowId;
  }

  public void setWorkflowId(String workflowId) {
    this.workflowId = workflowId;
  }

  public ExecutionStatus getStatus() {
    return status;
  }

  public void setStatus(ExecutionStatus status) {
    this.status = status;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }

  public Instant getLastActivityAt() {
    return lastActivityAt;
  }

  public void setLastActivityAt(Instant lastActivityAt) {
    this.lastActivityAt = lastActivityAt;
  }

  public int getTotalIterations() {
    return totalIterations;
  }

  public void setTotalIterations(int totalIterations) {
    this.totalIterations = totalIterations;
  }

  public int getMessagesProcessed() {
    return messagesProcessed;
  }

  public void setMessagesProcessed(int messagesProcessed) {
    this.messagesProcessed = messagesProcessed;
  }

  public boolean isPaused() {
    return paused;
  }

  public void setPaused(boolean paused) {
    this.paused = paused;
  }

  public boolean isCancelled() {
    return cancelled;
  }

  public void setCancelled(boolean cancelled) {
    this.cancelled = cancelled;
  }
}
