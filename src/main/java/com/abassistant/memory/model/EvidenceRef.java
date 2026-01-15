package com.abassistant.memory.model;

import java.util.HashMap;
import java.util.Map;

public class EvidenceRef {
  private String sourceType;
  private String eventType;
  private Map<String, Object> ref = new HashMap<String, Object>();

  public String getSourceType() {
    return sourceType;
  }

  public void setSourceType(String sourceType) {
    this.sourceType = sourceType;
  }

  public String getEventType() {
    return eventType;
  }

  public void setEventType(String eventType) {
    this.eventType = eventType;
  }

  public Map<String, Object> getRef() {
    return ref;
  }

  public void setRef(Map<String, Object> ref) {
    this.ref = ref == null ? new HashMap<String, Object>() : ref;
  }
}

