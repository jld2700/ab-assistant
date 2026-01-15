package com.abassistant.memory.model;

public class EpisodicMemoryEntry {
  private String id;
  private String ownerId;
  private String sessionId;
  private String workflowId;
  private String stepId;
  private String eventType;
  private String text;
  private double importance;
  private long createdAt;
  private EvidenceRef evidenceRef;
  private String vectorId;

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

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

  public String getWorkflowId() {
    return workflowId;
  }

  public void setWorkflowId(String workflowId) {
    this.workflowId = workflowId;
  }

  public String getStepId() {
    return stepId;
  }

  public void setStepId(String stepId) {
    this.stepId = stepId;
  }

  public String getEventType() {
    return eventType;
  }

  public void setEventType(String eventType) {
    this.eventType = eventType;
  }

  public String getText() {
    return text;
  }

  public void setText(String text) {
    this.text = text;
  }

  public double getImportance() {
    return importance;
  }

  public void setImportance(double importance) {
    this.importance = importance;
  }

  public long getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(long createdAt) {
    this.createdAt = createdAt;
  }

  public EvidenceRef getEvidenceRef() {
    return evidenceRef;
  }

  public void setEvidenceRef(EvidenceRef evidenceRef) {
    this.evidenceRef = evidenceRef;
  }

  public String getVectorId() {
    return vectorId;
  }

  public void setVectorId(String vectorId) {
    this.vectorId = vectorId;
  }
}

